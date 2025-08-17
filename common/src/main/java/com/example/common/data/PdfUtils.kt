package com.example.common.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.BillSettlement
import com.example.common.data.entities.Booking
import com.example.common.data.entities.Hotel
import com.example.common.data.entities.OrderItem
import com.itextpdf.text.Document
import com.itextpdf.text.Paragraph
import com.itextpdf.text.Font
import com.itextpdf.text.FontFactory
import com.itextpdf.text.PageSize
import com.itextpdf.text.Phrase
import com.itextpdf.text.pdf.PdfWriter
import com.itextpdf.text.pdf.PdfPTable
import com.itextpdf.text.pdf.PdfPCell
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

object PdfUtils {

    private fun getRegularFont(size: Float = 11f) = FontFactory.getFont(FontFactory.HELVETICA, size, Font.NORMAL)
    private fun getBoldFont(size: Float = 11f) = FontFactory.getFont(FontFactory.HELVETICA_BOLD, size, Font.BOLD)

    fun generateFoodBill(
        context: Context,
        hotel: Hotel,
        bedroom: Bedroom,
        orderItems: List<OrderItem>,
        quantities: List<Int>,
        guestName: String,
        billNote: String = "",
        discount: Double = 0.0,
        billNumber: String? = null
    ) {
        generatePdf(
            context,
            fileName = "FoodBill_${billNumber ?: System.currentTimeMillis()}.pdf",
            header = "FOOD BILL${if (billNumber != null) " - Bill No: $billNumber" else ""}",
            tableColumns = 7
        ) { document ->
            val dateFormat = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.US)
            val currentDate = dateFormat.format(Date())
            document.add(Paragraph("Hotel Name: ${hotel.name}", getBoldFont(14f)))
            document.add(Paragraph("GSTIN: ${hotel.gstNumber ?: "-"}", getRegularFont(11f)))
            document.add(Paragraph("Address: ${hotel.address}", getRegularFont(11f)))
            document.add(Paragraph("Hotel Code: ${hotel.code}", getRegularFont(11f)))
            document.add(Paragraph("Date & Time: $currentDate", getRegularFont(11f)))
            document.add(Paragraph("Room: ${bedroom.roomName} | Guest: $guestName", getRegularFont(11f)))
            if (billNumber != null) {
                document.add(Paragraph("Bill Number: $billNumber", getRegularFont(11f)))
            }
            document.add(Paragraph(" "))
            val table = PdfPTable(7)
            table.widthPercentage = 100f
            val bold = getBoldFont(11f)
            val regular = getRegularFont(11f)
            val headers = listOf("Item", "Qty", "Rate", "Total", "GST%", "CGST", "SGST")
            headers.forEach { table.addCell(PdfPCell(Phrase(it, bold))) }
            var totalCost = 0.0
            var totalCgst = 0.0
            var totalSgst = 0.0
            orderItems.forEachIndexed { index, item ->
                val qty = quantities.getOrElse(index) { 0 }
                if (qty > 0) {
                    val itemTotal = item.cost * qty
                    val gstRate = item.gst
                    val cgst = itemTotal * (gstRate / 200.0)
                    val sgst = itemTotal * (gstRate / 200.0)
                    totalCost += itemTotal
                    totalCgst += cgst
                    totalSgst += sgst
                    table.addCell(PdfPCell(Phrase(item.name, regular)))
                    table.addCell(PdfPCell(Phrase(qty.toString(), regular)))
                    table.addCell(PdfPCell(Phrase("₹%.2f".format(item.cost), regular)))
                    table.addCell(PdfPCell(Phrase("₹%.2f".format(itemTotal), regular)))
                    table.addCell(PdfPCell(Phrase("%.1f%%".format(gstRate), regular)))
                    table.addCell(PdfPCell(Phrase("₹%.2f".format(cgst), regular)))
                    table.addCell(PdfPCell(Phrase("₹%.2f".format(sgst), regular)))
                }
            }
            document.add(table)
            val subtotal = totalCost
            val totalTax = totalCgst + totalSgst
            val discountAmount = when {
                discount < 0 -> -discount
                discount > 0 -> (subtotal + totalTax) * discount / 100.0
                else -> 0.0
            }
            val grandTotal = (subtotal + totalTax - discountAmount).coerceAtLeast(0.0)
            document.add(Paragraph("Total Taxable Amount: ₹%.2f".format(subtotal), getBoldFont()))
            document.add(Paragraph("Total CGST: ₹%.2f".format(totalCgst), getRegularFont()))
            document.add(Paragraph("Total SGST: ₹%.2f".format(totalSgst), getRegularFont()))
            if (discountAmount > 0.0) {
                val label = if (discount > 0) "Discount (${discount.toInt()}%)" else "Discount"
                document.add(Paragraph("$label: -₹%.2f".format(discountAmount), getRegularFont()))
            }
            document.add(Paragraph("Grand Total: ₹%.2f".format(grandTotal), getBoldFont()))
            if (billNote.isNotEmpty()) {
                document.add(Paragraph("Note: $billNote", getRegularFont(10f)))
            }
            document.add(Paragraph("Authorized Signatory", getRegularFont(12f)))
        }
    }

    fun generateRoomBill(
        context: Context,
        booking: Booking,
        hotel: Hotel?,
        bedrooms: List<Bedroom>,
        billNumber: String,
        share: Boolean = false
    ) {
        generatePdf(
            context,
            fileName = "RoomBill_${billNumber}.pdf",
            header = "ROOM BILL - Bill No: $billNumber",
            tableColumns = 6
        ) { document ->
            val hotelName = hotel?.name ?: "Hotel"
            val gstin = hotel?.gstNumber ?: "N/A"
            val hsnCode = "996311"
            val guestName = booking.guestName
            val roomNames = bedrooms.map { it.roomName }
            val checkIn = booking.checkInDate
            val checkOut = booking.checkOutDate
            val sdfDate = SimpleDateFormat("dd-MMM-yyyy", Locale.getDefault())
            val sdfShort = SimpleDateFormat("dd-MMM-yy", Locale.getDefault())
            val dateFormat = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.US)
            val currentDate = dateFormat.format(Date())

            document.add(Paragraph("Hotel Name: $hotelName", getBoldFont(14f)))
            document.add(Paragraph("GSTIN: $gstin", getRegularFont(11f)))
            document.add(Paragraph("Address: ${hotel?.address ?: "N/A"}", getRegularFont(11f)))
            document.add(Paragraph("Hotel Code: ${hotel?.code ?: "N/A"}", getRegularFont(11f)))
            document.add(Paragraph("Date & Time: $currentDate", getRegularFont(11f)))
            document.add(Paragraph("Bill Number: $billNumber", getRegularFont(11f)))
            document.add(Paragraph("Guest Name: $guestName", getRegularFont(11f)))
            document.add(Paragraph("Room No(s): ${roomNames.joinToString(", ")}", getRegularFont(11f)))
            document.add(Paragraph("Stay: ${sdfDate.format(checkIn)} to ${sdfDate.format(checkOut)}", getRegularFont(11f)))
            document.add(Paragraph("HSN Code: $hsnCode", getRegularFont(11f)))
            document.add(Paragraph(" "))

            val nights = getNightsList(checkIn, checkOut)
            val roomCount = roomNames.size
            val totalRoomNights = nights.size * roomCount
            val rentPerRoomPerNight = booking.finalPrice / standardRoomNights(totalRoomNights)
            val gstRate = when {
                rentPerRoomPerNight < 1000 -> 0.0
                rentPerRoomPerNight <= 7500 -> 12.0
                else -> 18.0
            }

            val table = PdfPTable(6)
            table.widthPercentage = 100f
            table.setWidths(floatArrayOf(2f, 2f, 2f, 2f, 2f, 2f))
            val bold = getBoldFont(11f)
            val regular = getRegularFont(11f)
            val headers = listOf("Date", "Room No", "Base Rent", "GST Rate", "GST Amount", "Total Amount")
            headers.forEach { table.addCell(PdfPCell(Phrase(it, bold))) }

            var totalAmount = 0.0
            for (date in nights) {
                val dateStr = sdfShort.format(date)
                for (room in roomNames) {
                    val base = rentPerRoomPerNight / (1 + gstRate / 100)
                    val gst = rentPerRoomPerNight - base
                    val total = rentPerRoomPerNight
                    table.addCell(PdfPCell(Phrase(dateStr, regular)))
                    table.addCell(PdfPCell(Phrase(room, regular)))
                    table.addCell(PdfPCell(Phrase("₹%.2f".format(base), regular)))
                    table.addCell(PdfPCell(Phrase("${gstRate.toInt()}%", regular)))
                    table.addCell(PdfPCell(Phrase("₹%.2f".format(gst), regular)))
                    table.addCell(PdfPCell(Phrase("₹%.2f".format(total), regular)))
                    totalAmount += total
                }
            }

            repeat(5) { table.addCell(PdfPCell(Phrase("", regular))) }
            table.addCell(PdfPCell(Phrase("₹%.2f".format(totalAmount), bold)))
            document.add(table)

            document.add(Paragraph("Total Amount: ₹%.2f".format(totalAmount), getBoldFont()))
            document.add(Paragraph("Authorized Signatory", getRegularFont(12f)))
        }

        if (share) {
            sharePdf(context, "RoomBill_${billNumber}.pdf")
        }
    }

    fun generateRoomBillFromPaid(
        context: Context,
        bill: BillSettlement,
        share: Boolean = false
    ) {
        generatePdf(
            context,
            fileName = "RoomBill_${bill.billNumber ?: bill.id}.pdf",
            header = "ROOM BILL (PAID) - Bill No: ${bill.billNumber ?: bill.id}",
            tableColumns = 6
        ) { document ->
            if (bill.billDetails != null) {
                // Parse billDetails to extract components
                val lines = bill.billDetails.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                var inTable = false
                val table = PdfPTable(6)
                table.widthPercentage = 100f
                table.setWidths(floatArrayOf(2f, 2f, 2f, 2f, 2f, 2f))
                val bold = getBoldFont(11f)
                val regular = getRegularFont(11f)

                for (line in lines) {
                    when {
                        line.startsWith("Room Bill Preview") -> {
                            // Skip, as header is set by generatePdf
                        }
                        line.startsWith("Hotel Name: ") -> {
                            document.add(Paragraph(line, getBoldFont(14f)))
                        }
                        line.startsWith("GSTIN: ") || line.startsWith("Address: ") ||
                                line.startsWith("Hotel Code: ") || line.startsWith("Date & Time: ") ||
                                line.startsWith("Bill No: ") || line.startsWith("Guest Name: ") ||
                                line.startsWith("Room No(s): ") || line.startsWith("Stay: ") ||
                                line.startsWith("HSN Code: ") -> {
                            document.add(Paragraph(line, getRegularFont(11f)))
                        }
                        line.startsWith("| Date      |") -> {
                            inTable = true
                            val headers = listOf("Date", "Room No", "Base Rent", "GST Rate", "GST Amount", "Total Amount")
                            headers.forEach { table.addCell(PdfPCell(Phrase(it, bold))) }
                        }
                        inTable && line.startsWith("| ") && !line.startsWith("| **Total**") -> {
                            val parts = line.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                            if (parts.size == 6) {
                                parts.forEach { table.addCell(PdfPCell(Phrase(it, regular))) }
                            }
                        }
                        line.startsWith("| **Total**") -> {
                            inTable = false
                            repeat(5) { table.addCell(PdfPCell(Phrase("", regular))) }
                            val total = line.substringAfter("**₹").substringBefore("**").trim()
                            table.addCell(PdfPCell(Phrase("₹$total", bold)))
                        }
                    }
                }
                document.add(Paragraph(" ", getRegularFont()))
                document.add(table)
                // Use totals from billDetails to avoid discrepancies
                val totalLine = lines.find { it.startsWith("| **Total**") }
                val totalAmount = totalLine?.substringAfter("**₹")?.substringBefore("**")?.trim()?.toDoubleOrNull() ?: bill.grandTotal
                document.add(Paragraph("Total Amount: ₹%.2f".format(totalAmount), getBoldFont()))
                document.add(Paragraph("Subtotal: ₹%.2f".format(bill.subtotal), getBoldFont()))
                document.add(Paragraph("Discount: ₹%.2f".format(bill.discount), getRegularFont()))
                document.add(Paragraph("Grand Total: ₹%.2f".format(totalAmount), getBoldFont()))
                document.add(Paragraph("Authorized Signatory", getRegularFont(12f)))
            } else {
                Log.e("PdfUtils", "billDetails is null for bill: ${bill.billNumber ?: bill.id}")
                if (context is Activity) {
                    Toast.makeText(context, "Error: Bill details not available", Toast.LENGTH_SHORT).show()
                }
                // Minimal output to avoid blank PDF
                document.add(Paragraph("Bill Number: ${bill.billNumber ?: bill.id}", getRegularFont(11f)))
                document.add(Paragraph("Guest Name: ${bill.guestName}", getRegularFont(11f)))
                document.add(Paragraph("Room: ${bill.roomName}", getRegularFont(11f)))
                document.add(Paragraph("Subtotal: ₹%.2f".format(bill.subtotal), getBoldFont()))
                document.add(Paragraph("Discount: ₹%.2f".format(bill.discount), getRegularFont()))
                document.add(Paragraph("Grand Total: ₹%.2f".format(bill.grandTotal), getBoldFont()))
                document.add(Paragraph("Authorized Signatory", getRegularFont(12f)))
            }
        }

        if (share) {
            sharePdf(context, "RoomBill_${bill.billNumber ?: bill.id}.pdf")
        }
    }

    fun generateKot(
        context: Context,
        bedroom: Bedroom,
        orderItems: List<OrderItem>,
        quantities: List<Int>,
        note: String = "",
        kotTitle: String = "KITCHEN ORDER TICKET",
        orderNumber: String? = null
    ) {
        generatePdf(
            context,
            fileName = "KOT${orderNumber?.let { "_$it" } ?: ""}.pdf",
            header = kotTitle,
            tableColumns = 3
        ) { document ->
            document.add(Paragraph("Room: ${bedroom.roomName}", getBoldFont(13f)))
            if (orderNumber != null) {
                document.add(Paragraph("Order No: $orderNumber", getBoldFont(12f)))
            }
            document.add(Paragraph(" "))
            val table = PdfPTable(3)
            table.widthPercentage = 100f
            val bold = getBoldFont(11f)
            val regular = getRegularFont(11f)
            table.addCell(PdfPCell(Phrase("Item", bold)))
            table.addCell(PdfPCell(Phrase("Qty", bold)))
            table.addCell(PdfPCell(Phrase("Note", bold)))
            orderItems.forEachIndexed { index, item ->
                val qty = quantities.getOrElse(index) { 0 }
                if (qty > 0) {
                    table.addCell(PdfPCell(Phrase(item.name, regular)))
                    table.addCell(PdfPCell(Phrase(qty.toString(), regular)))
                    table.addCell(PdfPCell(Phrase(note, regular)))
                }
            }
            document.add(table)
        }
    }

    fun generateFoodBillFromPaid(
        context: Context,
        bill: BillSettlement,
        items: List<OrderItem>,
        share: Boolean = false
    ) {
        generatePdf(
            context,
            fileName = "FoodBill_${bill.billNumber ?: bill.id}.pdf",
            header = "FOOD BILL (PAID) - Bill No: ${bill.billNumber ?: bill.id}",
            tableColumns = 4
        ) { document ->
            val dateFormat = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault())
            val currentDate = dateFormat.format(Date(bill.settledAt))
            val bold = getBoldFont(11f)
            val regular = getRegularFont(11f)
            document.add(Paragraph("Hotel Name: Kitchen Expert", getBoldFont(14f)))
            document.add(Paragraph("Room: ${bill.roomName}", regular))
            document.add(Paragraph("Guest: ${bill.guestName}", regular))
            document.add(Paragraph("Bill Type: ${bill.billType}", regular))
            document.add(Paragraph("Settled At: $currentDate", regular))
            document.add(Paragraph("Generated By: ${bill.generatedBy ?: "Unknown"}", regular))
            document.add(Paragraph(" "))
            val table = PdfPTable(4)
            table.widthPercentage = 100f
            val headers = listOf("Item", "Qty", "Rate", "Amount")
            headers.forEach { header -> table.addCell(PdfPCell(Phrase(header, bold))) }
            items.forEach { item ->
                table.addCell(PdfPCell(Phrase(item.name, regular)))
                table.addCell(PdfPCell(Phrase(item.quantity.toString(), regular)))
                table.addCell(PdfPCell(Phrase("₹%.2f".format(item.cost), regular)))
                table.addCell(PdfPCell(Phrase("₹%.2f".format(item.cost * item.quantity), regular)))
            }
            document.add(table)
            document.add(Paragraph("Subtotal: ₹%.2f".format(bill.subtotal), getBoldFont()))
            document.add(Paragraph("Discount: ₹%.2f".format(bill.discount), getRegularFont()))
            document.add(Paragraph("Grand Total: ₹%.2f".format(bill.grandTotal), getBoldFont()))
        }

        if (share) {
            sharePdf(context, "FoodBill_${bill.billNumber ?: bill.id}.pdf")
        }
    }

    private fun generatePdf(
        context: Context,
        fileName: String,
        header: String,
        tableColumns: Int,
        contentBuilder: (Document) -> Unit
    ) {
        try {
            val pdfFile = File(context.cacheDir, fileName)
            val document = Document(PageSize.A4)
            PdfWriter.getInstance(document, FileOutputStream(pdfFile))
            document.open()
            document.add(Paragraph(header, getBoldFont(16f)))
            contentBuilder(document)
            document.close()
            printPdf(context, pdfFile, fileName)
        } catch (e: Exception) {
            Log.e("PdfUtils", "Error generating $fileName: ${e.message}")
            if (context is Activity) {
                Toast.makeText(context, "Error generating $fileName", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun printPdf(context: Context, pdfFile: File, fileName: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", pdfFile)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val jobName = "${fileName}_${System.currentTimeMillis()}"
        printManager.print(jobName, object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: android.os.CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: android.os.Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(fileName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out android.print.PageRange>?,
                destination: android.os.ParcelFileDescriptor?,
                cancellationSignal: android.os.CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    pdfFile.inputStream().use { input ->
                        destination?.fileDescriptor?.let { fd ->
                            FileOutputStream(fd).use { output ->
                                input.copyTo(output)
                            }
                        }
                    }
                    callback?.onWriteFinished(arrayOf(android.print.PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }, null)
    }

    fun sharePdf(context: Context, fileName: String) {
        try {
            val pdfFile = File(context.cacheDir, fileName)
            if (!pdfFile.exists()) {
                if (context is Activity) {
                    Toast.makeText(context, "Error: PDF file not found", Toast.LENGTH_SHORT).show()
                }
                Log.e("PdfUtils", "Share failed: $fileName does not exist")
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", pdfFile)
            val shareIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_STREAM, uri)
                type = "application/pdf"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share $fileName"))
        } catch (e: Exception) {
            Log.e("PdfUtils", "Error sharing $fileName: ${e.message}")
            if (context is Activity) {
                Toast.makeText(context, "Error sharing $fileName", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun getNightsList(startDate: Date, endDate: Date): List<Date> {
        val result = mutableListOf<Date>()
        val calendar = Calendar.getInstance().apply { time = startDate }
        while (calendar.time.before(endDate)) {
            result.add(calendar.time)
            calendar.add(Calendar.DATE, 1)
        }
        return result
    }

    private fun standardRoomNights(roomNights: Int): Int {
        return if (roomNights == 0) 1 else roomNights
    }
}