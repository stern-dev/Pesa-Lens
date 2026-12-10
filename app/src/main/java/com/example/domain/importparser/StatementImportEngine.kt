package com.example.domain.importparser

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.DefaultCategories
import com.example.data.model.FinancialTransaction
import com.example.data.model.ImportFormat
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.Inflater
import kotlin.math.abs

data class ParsedImportRow(
    val rowIndex: Int,
    val dateMillis: Long,
    val description: String,
    val amount: Double,
    val txType: TransactionType,
    val suggestedCategory: String,
    val referenceNumber: String?,
    val rawLine: String,
    val possibleDuplicate: Boolean,
    val duplicateReason: String?,
    val ambiguous: Boolean,
    val ambiguousReason: String?,
    val approved: Boolean
)

data class ImportPreviewResult(
    val fileName: String,
    val format: ImportFormat,
    val rows: List<ParsedImportRow>,
    val warnings: List<String>
)

object StatementImportEngine {
    private const val MAX_FILE_BYTES = 5 * 1024 * 1024

    val cleanCsvTemplate: String = buildString {
        appendLine("Date,Description,Amount,Type,Category,Reference,Notes")
        appendLine("05/12/2026,Naivas Supermarket Westlands,3450.00,EXPENSE,Food,TKL91AB12,Weekly groceries")
        appendLine("04/12/2026,Monthly Salary Credit,115000.00,INCOME,Salary,SAL202612,Employer payroll")
        appendLine("03/12/2026,KPLC Prepaid Tokens,2000.00,EXPENSE,Utilities,KPL88210,Electricity")
        appendLine("02/12/2026,CIC MMF Top-Up,10000.00,SAVINGS_CONTRIBUTION,Savings,MMF77210,Emergency fund")
    }

    fun parseFromUri(
        contentResolver: ContentResolver,
        uri: Uri,
        existingTransactions: List<FinancialTransaction>,
        timezoneId: String = "Africa/Nairobi"
    ): Result<ImportPreviewResult> {
        return try {
            val (fileName, fileSize) = queryFileMeta(contentResolver, uri)
            if (fileSize > MAX_FILE_BYTES) {
                return Result.failure(IllegalArgumentException("File exceeds 5 MB safety limit."))
            }
            val bytes = contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_FILE_BYTES) {
                        return Result.failure(IllegalArgumentException("File exceeds 5 MB safety limit."))
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return Result.failure(IllegalArgumentException("Unable to read selected file."))

            val isPdf = fileName.endsWith(".pdf", ignoreCase = true) ||
                (bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "%PDF")

            if (isPdf) {
                parsePdfBytes(fileName, bytes, existingTransactions, timezoneId)
            } else {
                val text = bytes.toString(Charsets.UTF_8)
                parseCsvText(fileName, text, existingTransactions, timezoneId)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseCsvText(
        fileName: String,
        rawText: String,
        existingTransactions: List<FinancialTransaction>,
        timezoneId: String = "Africa/Nairobi"
    ): Result<ImportPreviewResult> {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected CSV file is empty."))
        }

        val headerIndex = lines.indexOfFirst { line ->
            val lower = line.lowercase(Locale.US)
            lower.contains("date") || lower.contains("completion time") || lower.contains("details")
        }.coerceAtLeast(0)

        val headers = splitCsvLine(lines[headerIndex]).map { it.lowercase(Locale.US).trim() }
        val isMpesa = headers.any { it.contains("receipt") || it.contains("paid in") || it.contains("withdrawn") }
        val format = if (isMpesa) ImportFormat.MPESA_CSV else ImportFormat.CSV

        val rows = mutableListOf<ParsedImportRow>()
        val warnings = mutableListOf<String>()

        for (idx in (headerIndex + 1) until lines.size) {
            val rawLine = lines[idx]
            val cols = splitCsvLine(rawLine)
            if (cols.size < 2) continue

            val parsed = if (isMpesa) {
                parseMpesaCsvRow(idx, cols, headers, rawLine, existingTransactions, timezoneId)
            } else {
                parseGenericCsvRow(idx, cols, headers, rawLine, existingTransactions, timezoneId)
            }
            if (parsed != null) rows += parsed
        }

        if (rows.isEmpty()) {
            warnings += "No recognizable transaction rows found. Try the PesaLens clean CSV template."
            return Result.failure(IllegalArgumentException(warnings.first()))
        }

        return Result.success(
            ImportPreviewResult(
                fileName = fileName,
                format = format,
                rows = rows,
                warnings = warnings
            )
        )
    }

    private fun parsePdfBytes(
        fileName: String,
        bytes: ByteArray,
        existingTransactions: List<FinancialTransaction>,
        timezoneId: String
    ): Result<ImportPreviewResult> {
        val extractedLines = extractPdfTextLines(bytes)
        if (extractedLines.isEmpty()) {
            return Result.failure(
                IllegalArgumentException(
                    "This PDF appears scanned or encrypted. Export as text-based CSV or use the PesaLens clean CSV template."
                )
            )
        }

        val rows = mutableListOf<ParsedImportRow>()
        val dateRegex = Regex("""(\d{2}[/-]\d{2}[/-]\d{2,4}|\d{4}-\d{2}-\d{2})""")
        val amountRegex = Regex("""(-?\d{1,3}(?:,\d{3})*(?:\.\d{1,2})|-?\d+\.\d{2})""")
        val refRegex = Regex("""\b([A-Z0-9]{8,12})\b""")

        extractedLines.forEachIndexed { idx, line ->
            val dateMatch = dateRegex.find(line) ?: return@forEachIndexed
            val amountMatches = amountRegex.findAll(line).toList()
            if (amountMatches.isEmpty()) return@forEachIndexed

            val rawAmt = amountMatches.first().value.replace(",", "").toDoubleOrNull() ?: return@forEachIndexed
            if (abs(rawAmt) < 0.01) return@forEachIndexed

            val dateMs = parseDateFlexible(dateMatch.value, timezoneId)
            val cleanedDesc = line
                .replace(dateMatch.value, "")
                .replace(amountMatches.first().value, "")
                .trim()
                .take(150)
                .ifBlank { "PDF Statement Entry" }
            val ref = refRegex.find(cleanedDesc)?.value
            val isIncome = line.contains("credit", ignoreCase = true) ||
                line.contains("received", ignoreCase = true) ||
                line.contains("deposit", ignoreCase = true)
            val txType = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE
            val cat = suggestCategory(cleanedDesc, txType)
            val dupReason = findDuplicateReason(dateMs ?: System.currentTimeMillis(), abs(rawAmt), cleanedDesc, ref, existingTransactions)

            rows += ParsedImportRow(
                rowIndex = idx + 1,
                dateMillis = dateMs ?: System.currentTimeMillis(),
                description = cleanedDesc,
                amount = abs(rawAmt),
                txType = txType,
                suggestedCategory = cat,
                referenceNumber = ref,
                rawLine = line.take(480),
                possibleDuplicate = dupReason != null,
                duplicateReason = dupReason,
                ambiguous = dateMs == null,
                ambiguousReason = if (dateMs == null) "Date inferred" else "Verify credit/debit direction",
                approved = dupReason == null && dateMs != null
            )
        }

        if (rows.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("No structured transaction rows could be extracted from this PDF. Use the CSV template for reliable imports.")
            )
        }

        return Result.success(
            ImportPreviewResult(
                fileName = fileName,
                format = ImportFormat.PDF,
                rows = rows,
                warnings = listOf("PDF records always require manual review of debit/credit classification before committing.")
            )
        )
    }

    private fun parseMpesaCsvRow(
        idx: Int,
        cols: List<String>,
        headers: List<String>,
        rawLine: String,
        existingTransactions: List<FinancialTransaction>,
        timezoneId: String
    ): ParsedImportRow? {
        fun col(vararg names: String): String {
            val i = headers.indexOfFirst { h -> names.any { n -> h.contains(n) } }
            return if (i in cols.indices) cols[i].trim() else ""
        }
        val ref = col("receipt").ifBlank { null }
        val dateStr = col("completion", "date", "time")
        val details = col("details", "description", "particulars").ifBlank { "M-PESA Transaction" }
        val paidIn = col("paid in", "credit").replace(",", "").replace("KSh", "", true).trim().toDoubleOrNull() ?: 0.0
        val withdrawn = abs(col("withdrawn", "debit", "paid out").replace(",", "").replace("KSh", "", true).trim().toDoubleOrNull() ?: 0.0)

        val amount = if (paidIn > 0.0) paidIn else withdrawn
        if (amount <= 0.0) return null

        val txType = when {
            paidIn > 0.0 -> TransactionType.INCOME
            details.contains("fuliza", true) || details.contains("loan", true) || details.contains("kcb m-pesa", true) -> TransactionType.DEBT_REPAYMENT
            details.contains("m-shwari", true) || details.contains("lock savings", true) || details.contains("mmf", true) -> TransactionType.SAVINGS_CONTRIBUTION
            else -> TransactionType.EXPENSE
        }

        val parsedDate = parseDateFlexible(dateStr, timezoneId)
        val dateMs = parsedDate ?: System.currentTimeMillis()
        val category = suggestCategory(details, txType)
        val dupReason = findDuplicateReason(dateMs, amount, details, ref, existingTransactions)
        val ambiguous = parsedDate == null || category == "Other"

        return ParsedImportRow(
            rowIndex = idx,
            dateMillis = dateMs,
            description = details.take(150),
            amount = amount,
            txType = txType,
            suggestedCategory = category,
            referenceNumber = ref?.take(64),
            rawLine = rawLine.take(480),
            possibleDuplicate = dupReason != null,
            duplicateReason = dupReason,
            ambiguous = ambiguous,
            ambiguousReason = when {
                parsedDate == null -> "Unrecognized date format"
                category == "Other" -> "Category uncertain — review recommended"
                else -> null
            },
            approved = dupReason == null && !ambiguous
        )
    }

    private fun parseGenericCsvRow(
        idx: Int,
        cols: List<String>,
        headers: List<String>,
        rawLine: String,
        existingTransactions: List<FinancialTransaction>,
        timezoneId: String
    ): ParsedImportRow? {
        fun col(vararg names: String): String {
            val i = headers.indexOfFirst { h -> names.any { n -> h.contains(n) } }
            return if (i in cols.indices) cols[i].trim() else ""
        }
        val dateStr = col("date").ifBlank { cols.getOrNull(0).orEmpty() }
        val desc = col("description", "details", "narration", "merchant").ifBlank { cols.getOrNull(1).orEmpty() }
        val rawAmountStr = col("amount", "value").ifBlank { cols.getOrNull(2).orEmpty() }
            .replace(",", "")
            .replace("KSh", "", true)
            .replace("KES", "", true)
            .trim()
        val rawAmt = rawAmountStr.toDoubleOrNull() ?: return null
        val absAmount = abs(rawAmt)
        if (absAmount <= 0.0) return null

        val typeCol = col("type").uppercase(Locale.US)
        val txType = when {
            typeCol.contains("INCOME") || typeCol.contains("CREDIT") -> TransactionType.INCOME
            typeCol.contains("TRANSFER") -> TransactionType.TRANSFER
            typeCol.contains("SAVINGS") -> TransactionType.SAVINGS_CONTRIBUTION
            typeCol.contains("DEBT") || typeCol.contains("LOAN") -> TransactionType.DEBT_REPAYMENT
            typeCol.contains("EXPENSE") || typeCol.contains("DEBIT") -> TransactionType.EXPENSE
            rawAmt > 0.0 && typeCol.isBlank() && desc.contains("salary", true) -> TransactionType.INCOME
            rawAmt < 0.0 -> TransactionType.EXPENSE
            else -> TransactionType.EXPENSE
        }

        val explicitCat = col("category")
        val suggestedCat = if (explicitCat.isNotBlank()) explicitCat.take(40) else suggestCategory(desc, txType)
        val ref = col("reference", "ref", "receipt").ifBlank { null }
        val parsedDate = parseDateFlexible(dateStr, timezoneId)
        val dateMs = parsedDate ?: System.currentTimeMillis()
        val dupReason = findDuplicateReason(dateMs, absAmount, desc, ref, existingTransactions)
        val ambiguous = parsedDate == null || desc.isBlank() || (typeCol.isBlank() && rawAmt > 0.0)

        return ParsedImportRow(
            rowIndex = idx,
            dateMillis = dateMs,
            description = desc.ifBlank { "Imported Transaction" }.take(150),
            amount = absAmount,
            txType = txType,
            suggestedCategory = suggestedCat,
            referenceNumber = ref?.take(64),
            rawLine = rawLine.take(480),
            possibleDuplicate = dupReason != null,
            duplicateReason = dupReason,
            ambiguous = ambiguous,
            ambiguousReason = when {
                parsedDate == null -> "Date could not be parsed cleanly"
                typeCol.isBlank() && rawAmt > 0.0 -> "Type column missing; confirm Income vs Expense"
                else -> null
            },
            approved = dupReason == null && !ambiguous
        )
    }

    fun suggestCategory(description: String, txType: TransactionType): String {
        if (txType == TransactionType.INCOME) {
            val d = description.lowercase(Locale.US)
            return when {
                "salary" in d || "payroll" in d -> "Salary"
                "freelance" in d || "consult" in d || "upwork" in d -> "Freelance"
                "rent" in d -> "Rental"
                "dividend" in d || "interest" in d -> "Investments"
                else -> "Other Income"
            }
        }
        if (txType == TransactionType.SAVINGS_CONTRIBUTION) return "Savings"
        if (txType == TransactionType.DEBT_REPAYMENT) return "Debt Repayments"

        val d = description.lowercase(Locale.US)
        return when {
            "naivas" in d || "carrefour" in d || "quickmart" in d || "supermarket" in d || "java" in d || "food" in d -> "Food"
            "kplc" in d || "kenya power" in d || "water" in d || "zuku" in d || "token" in d -> "Utilities"
            "safaricom" in d || "airtel" in d || "airtime" in d || "bundle" in d || "fibre" in d -> "Communication"
            "uber" in d || "bolt" in d || "little" in d || "total" in d || "shell" in d || "rubis" in d || "matatu" in d || "sgr" in d -> "Transport"
            "rent" in d || "landlord" in d || "apartment" in d -> "Housing"
            "hospital" in d || "clinic" in d || "pharmacy" in d || "aga khan" in d || "nhif" in d || "sha" in d -> "Healthcare"
            "school" in d || "tuition" in d || "university" in d || "books" in d -> "Education"
            "loan" in d || "fuliza" in d || "tala" in d || "branch" in d || "m-shwari" in d -> "Debt Repayments"
            "mmf" in d || "sacco" in d || "cic" in d -> "Savings"
            "family" in d || "mum" in d || "dad" in d -> "Family Support"
            "netflix" in d || "showmax" in d || "cinema" in d || "bar" in d -> "Entertainment"
            else -> if (DefaultCategories.expenseCategories.contains("Other")) "Other" else "Other"
        }
    }

    private fun findDuplicateReason(
        dateMillis: Long,
        amount: Double,
        description: String,
        referenceNumber: String?,
        existing: List<FinancialTransaction>
    ): String? {
        for (tx in existing) {
            if (!referenceNumber.isNullOrBlank() &&
                tx.referenceNumber.equals(referenceNumber, ignoreCase = true)
            ) {
                return "Matches existing reference $referenceNumber"
            }
            val within48h = abs(tx.dateMillis - dateMillis) <= 48L * 3600_000L
            val sameAmt = abs(tx.amount - amount) < 0.01
            val sameDesc = tx.description.trim().equals(description.trim(), ignoreCase = true)
            if (within48h && sameAmt && sameDesc) {
                return "Similar amount & description already recorded"
            }
        }
        return null
    }

    private fun parseDateFlexible(raw: String, timezoneId: String): Long? {
        val cleaned = raw.trim().substringBefore(" ")
        val patterns = listOf("dd/MM/yyyy", "yyyy-MM-dd", "dd-MM-yyyy", "dd/MM/yy", "MM/dd/yyyy")
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        for (p in patterns) {
            try {
                val sdf = SimpleDateFormat(p, Locale.US).apply {
                    isLenient = false
                    timeZone = tz
                }
                val parsed = sdf.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result += sb.toString()
                    sb.clear()
                }
                else -> sb.append(ch)
            }
        }
        result += sb.toString()
        return result
    }

    private fun extractPdfTextLines(bytes: ByteArray): List<String> {
        val rawAscii = String(bytes, Charsets.ISO_8859_1)
        val collected = mutableListOf<String>()
        extractTjStrings(rawAscii, collected)

        // Attempt FlateDecode stream inflation for standard generated bank/M-PESA PDFs
        var searchIdx = 0
        while (true) {
            val streamStart = rawAscii.indexOf("stream", searchIdx)
            if (streamStart == -1) break
            val dataStart = when {
                rawAscii.startsWith("\r\n", streamStart + 6) -> streamStart + 8
                rawAscii.startsWith("\n", streamStart + 6) -> streamStart + 7
                else -> streamStart + 6
            }
            val streamEnd = rawAscii.indexOf("endstream", dataStart)
            if (streamEnd == -1) break
            if (streamEnd > dataStart && streamEnd - dataStart < 1_000_000) {
                try {
                    val inflater = Inflater()
                    inflater.setInput(bytes, dataStart, streamEnd - dataStart)
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    while (!inflater.finished()) {
                        val count = inflater.inflate(buf)
                        if (count == 0) break
                        out.write(buf, 0, count)
                    }
                    inflater.end()
                    val decoded = out.toString("ISO-8859-1")
                    extractTjStrings(decoded, collected)
                } catch (_: Exception) {
                }
            }
            searchIdx = streamEnd + 9
        }
        return collected.map { it.trim() }.filter { it.length >= 6 }
    }

    private fun extractTjStrings(content: String, out: MutableList<String>) {
        val tjRegex = Regex("""\(([^()]{3,200})\)\s*Tj""")
        tjRegex.findAll(content).forEach { m ->
            out += m.groupValues[1].replace("\\(", "(").replace("\\)", ")")
        }
        val tjArrayRegex = Regex("""\[([^\]]{3,400})\]\s*TJ""")
        tjArrayRegex.findAll(content).forEach { m ->
            val inner = Regex("""\(([^()]{1,120})\)""").findAll(m.groupValues[1])
                .joinToString("") { it.groupValues[1] }
            if (inner.length >= 6) out += inner
        }
    }

    private fun queryFileMeta(contentResolver: ContentResolver, uri: Uri): Pair<String, Long> {
        var name = "statement.csv"
        var size = 0L
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx != -1) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx != -1) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }
}
