package com.deva.mykhatha;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class PdfGenerator {

    // Amounts and dates in the statement must not follow the device locale,
    // otherwise a comma-decimal locale renders "1.500,50" and breaks parsing.
    private static final Locale STATEMENT_LOCALE = Locale.US;

    public static void generateAndSharePdf(Context context, String customerName, String balanceText, String entriesJsonStr) {
        generateAndSharePdf(context, customerName, balanceText, entriesJsonStr, "");
    }

    public static void generateAndSharePdf(Context context, String customerName, String balanceText, String entriesJsonStr, String profileName) {
        try {
            PdfDocument pdfDocument = new PdfDocument();

            int pageWidth = 595;  // A4 width in points
            int pageHeight = 842; // A4 height in points
            int margin = 36;
            int currentY = margin;

            // Sanitize Rupee symbol to "Rs. " for reliable PDF font rendering
            String safeBalanceText = balanceText.replace("₹", "Rs. ");

            Paint linePaint = new Paint();
            linePaint.setColor(Color.parseColor("#E2E8F0"));
            linePaint.setStrokeWidth(1);

            Paint titlePaint = new Paint();
            titlePaint.setColor(Color.parseColor("#2563EB")); // Primary Blue
            titlePaint.setTextSize(20);
            titlePaint.setFakeBoldText(true);
            titlePaint.setAntiAlias(true);

            Paint subTitlePaint = new Paint();
            subTitlePaint.setColor(Color.parseColor("#64748B"));
            subTitlePaint.setTextSize(9);
            subTitlePaint.setAntiAlias(true);

            Paint textPaint = new Paint();
            textPaint.setColor(Color.parseColor("#0F172A"));
            textPaint.setTextSize(9);
            textPaint.setAntiAlias(true);

            Paint rightTextPaint = new Paint(textPaint);
            rightTextPaint.setTextAlign(Paint.Align.RIGHT);

            Paint boldPaint = new Paint(textPaint);
            boldPaint.setFakeBoldText(true);
            boldPaint.setTextSize(10);

            Paint gavePaint = new Paint(textPaint);
            gavePaint.setColor(Color.parseColor("#DC2626")); // Red for Debit/Gave

            Paint gaveRightPaint = new Paint(rightTextPaint);
            gaveRightPaint.setColor(Color.parseColor("#DC2626"));

            Paint gotPaint = new Paint(textPaint);
            gotPaint.setColor(Color.parseColor("#16A34A")); // Green for Credit/Got

            Paint gotRightPaint = new Paint(rightTextPaint);
            gotRightPaint.setColor(Color.parseColor("#16A34A"));

            int pageNum = 1;
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create();
            PdfDocument.Page page = pdfDocument.startPage(pageInfo);
            Canvas canvas = page.getCanvas();

            // 1. App Header Banner with Profile Name
            String headerTitle = (profileName != null && !profileName.trim().isEmpty()) ? profileName.trim().toUpperCase(STATEMENT_LOCALE) : "MY KHATHA";
            String headerSubTitle = (profileName != null && !profileName.trim().isEmpty()) ? "MY KHATHA - LEDGER STATEMENT" : "Ledger Statement";

            canvas.drawText(headerTitle, margin, currentY + 18, titlePaint);

            subTitlePaint.setTextSize(11);
            subTitlePaint.setColor(Color.parseColor("#475569"));
            canvas.drawText(headerSubTitle, margin, currentY + 34, subTitlePaint);

            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", STATEMENT_LOCALE);
            String generatedAt = "Date: " + sdf.format(new Date());
            subTitlePaint.setTextSize(9);
            subTitlePaint.setColor(Color.parseColor("#64748B"));
            float dateWidth = subTitlePaint.measureText(generatedAt);
            canvas.drawText(generatedAt, pageWidth - margin - dateWidth, currentY + 18, subTitlePaint);

            currentY += 46;

            // Divider Line
            canvas.drawLine(margin, currentY, pageWidth - margin, currentY, linePaint);
            currentY += 16;

            // 2. Customer Summary Card
            Paint cardBg = new Paint();
            cardBg.setColor(Color.parseColor("#F8FAFC"));
            RectF cardRect = new RectF(margin, currentY, pageWidth - margin, currentY + 54);
            canvas.drawRoundRect(cardRect, 6, 6, cardBg);

            Paint cardBorder = new Paint();
            cardBorder.setStyle(Paint.Style.STROKE);
            cardBorder.setColor(Color.parseColor("#E2E8F0"));
            cardBorder.setStrokeWidth(1);
            canvas.drawRoundRect(cardRect, 6, 6, cardBorder);

            boldPaint.setTextSize(12);
            boldPaint.setColor(Color.parseColor("#1E293B"));
            canvas.drawText("Customer: " + customerName, margin + 12, currentY + 22, boldPaint);

            textPaint.setTextSize(10);
            textPaint.setColor(Color.parseColor("#334155"));
            canvas.drawText("Status: " + safeBalanceText, margin + 12, currentY + 40, textPaint);

            currentY += 68;

            // 3. Table Column Coordinates
            int col1 = margin + 8;                   // Date (Left)
            int col2 = margin + 100;                 // Note (Left)
            int col3 = margin + 310;                 // Gave (Dr) (Right - Red)
            int col4 = margin + 415;                 // Got (Cr) (Right - Green)
            int col5 = pageWidth - margin - 8;       // Balance (Right)

            // 4. Table Header
            Paint tableHeaderBg = new Paint();
            tableHeaderBg.setColor(Color.parseColor("#1E293B"));

            Paint thPaint = new Paint();
            thPaint.setColor(Color.WHITE);
            thPaint.setTextSize(9.5f);
            thPaint.setFakeBoldText(true);
            thPaint.setAntiAlias(true);

            Paint thRightPaint = new Paint(thPaint);
            thRightPaint.setTextAlign(Paint.Align.RIGHT);

            Paint thGavePaint = new Paint(thRightPaint);
            thGavePaint.setColor(Color.parseColor("#FCA5A5")); // Light Red for Gave Header

            Paint thGotPaint = new Paint(thRightPaint);
            thGotPaint.setColor(Color.parseColor("#86EFAC")); // Light Green for Got Header

            currentY = drawTableHeader(canvas, margin, pageWidth, currentY, tableHeaderBg, thPaint, thRightPaint, thGavePaint, thGotPaint, col1, col2, col3, col4, col5);

            // 5. Table Entries & Totals Tracking
            JSONArray entries = new JSONArray(entriesJsonStr);
            SimpleDateFormat dtFmt = new SimpleDateFormat("dd MMM yyyy", STATEMENT_LOCALE);
            double runningBal = 0;
            double totalGave = 0;
            double totalGot = 0;

            textPaint.setTextSize(9);

            for (int i = 0; i < entries.length(); i++) {
                // Page Overflow Check
                if (currentY + 26 > pageHeight - 50) {
                    drawFooter(canvas, pageWidth, pageHeight, margin, pageNum, subTitlePaint, profileName);
                    pdfDocument.finishPage(page);

                    pageNum++;
                    pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create();
                    page = pdfDocument.startPage(pageInfo);
                    canvas = page.getCanvas();

                    currentY = margin + 16;
                    currentY = drawTableHeader(canvas, margin, pageWidth, currentY, tableHeaderBg, thPaint, thRightPaint, thGavePaint, thGotPaint, col1, col2, col3, col4, col5);
                }

                JSONObject entry = entries.getJSONObject(i);
                long t = entry.optLong("t", 0);
                String type = entry.optString("type", "");
                double amt = entry.optDouble("amt", 0) / 100.0;
                String note = entry.optString("note", "");

                boolean isGave = "gave".equalsIgnoreCase(type);
                if (isGave) {
                    runningBal += amt;
                    totalGave += amt;
                } else {
                    runningBal -= amt;
                    totalGot += amt;
                }

                String dateStr = dtFmt.format(new Date(t));
                String gaveAmtStr = isGave ? String.format(STATEMENT_LOCALE, "Rs. %.2f", amt) : "-";
                String gotAmtStr = !isGave ? String.format(STATEMENT_LOCALE, "Rs. %.2f", amt) : "-";
                String balStr = String.format(STATEMENT_LOCALE, "Rs. %.2f %s", Math.abs(runningBal), runningBal > 0 ? "Dr" : "Cr");

                // Alternate Row Background
                if (i % 2 == 1) {
                    Paint rowBg = new Paint();
                    rowBg.setColor(Color.parseColor("#F8FAFC"));
                    canvas.drawRect(margin, currentY, pageWidth - margin, currentY + 24, rowBg);
                }

                int baselineY = currentY + 16;

                canvas.drawText(dateStr, col1, baselineY, textPaint);

                // Truncate Note if long
                if (note.length() > 28) {
                    note = note.substring(0, 25) + "...";
                }
                canvas.drawText(note, col2, baselineY, textPaint);

                // Gave (Red) and Got (Green) in separate columns
                if (isGave) {
                    canvas.drawText(gaveAmtStr, col3, baselineY, gaveRightPaint);
                    canvas.drawText(gotAmtStr, col4, baselineY, rightTextPaint);
                } else {
                    canvas.drawText(gaveAmtStr, col3, baselineY, rightTextPaint);
                    canvas.drawText(gotAmtStr, col4, baselineY, gotRightPaint);
                }

                canvas.drawText(balStr, col5, baselineY, rightTextPaint);

                // Bottom row border
                canvas.drawLine(margin, currentY + 24, pageWidth - margin, currentY + 24, linePaint);

                currentY += 24;
            }

            // 6. Total Summary Row at the end of entries
            if (currentY + 36 > pageHeight - 50) {
                drawFooter(canvas, pageWidth, pageHeight, margin, pageNum, subTitlePaint, profileName);
                pdfDocument.finishPage(page);

                pageNum++;
                pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create();
                page = pdfDocument.startPage(pageInfo);
                canvas = page.getCanvas();

                currentY = margin + 16;
            }

            Paint summaryBg = new Paint();
            summaryBg.setColor(Color.parseColor("#E2E8F0"));
            RectF sumRect = new RectF(margin, currentY, pageWidth - margin, currentY + 28);
            canvas.drawRoundRect(sumRect, 4, 4, summaryBg);

            int sumTextY = currentY + 18;
            boldPaint.setTextSize(9.5f);
            boldPaint.setColor(Color.parseColor("#0F172A"));
            canvas.drawText("TOTAL", col1, sumTextY, boldPaint);

            Paint boldGaveRightPaint = new Paint(gaveRightPaint);
            boldGaveRightPaint.setFakeBoldText(true);
            boldGaveRightPaint.setTextSize(9.5f);

            Paint boldGotRightPaint = new Paint(gotRightPaint);
            boldGotRightPaint.setFakeBoldText(true);
            boldGotRightPaint.setTextSize(9.5f);

            Paint boldRightTextPaint = new Paint(rightTextPaint);
            boldRightTextPaint.setFakeBoldText(true);
            boldRightTextPaint.setTextSize(9.5f);

            String totalGaveStr = String.format(STATEMENT_LOCALE, "Rs. %.2f", totalGave);
            String totalGotStr = String.format(STATEMENT_LOCALE, "Rs. %.2f", totalGot);
            double finalBal = totalGave - totalGot;
            String finalBalStr = String.format(STATEMENT_LOCALE, "Rs. %.2f %s", Math.abs(finalBal), finalBal > 0 ? "Dr" : "Cr");

            canvas.drawText(totalGaveStr, col3, sumTextY, boldGaveRightPaint);
            canvas.drawText(totalGotStr, col4, sumTextY, boldGotRightPaint);
            canvas.drawText(finalBalStr, col5, sumTextY, boldRightTextPaint);

            // Draw Footer on last page
            drawFooter(canvas, pageWidth, pageHeight, margin, pageNum, subTitlePaint, profileName);
            pdfDocument.finishPage(page);

            // Save PDF to a dedicated cache subdirectory that is the only path
            // exposed through FileProvider.
            String cleanName = customerName.replaceAll("[^a-zA-Z0-9_]", "_");
            File statementsDir = new File(context.getCacheDir(), "statements");
            if (!statementsDir.exists() && !statementsDir.mkdirs()) {
                throw new IllegalStateException("Could not prepare statement directory");
            }
            File pdfFile = new File(statementsDir, "Statement_" + cleanName + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(pdfFile)) {
                pdfDocument.writeTo(fos);
            } finally {
                pdfDocument.close();
            }

            // Share PDF Intent
            String authority = context.getPackageName() + ".fileprovider";
            Uri contentUri = FileProvider.getUriForFile(context, authority, pdfFile);

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("application/pdf");
            shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Ledger Statement - " + customerName);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            Intent chooser = Intent.createChooser(shareIntent, "Share PDF Statement via");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(context, "Error generating PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static int drawTableHeader(Canvas canvas, int margin, int pageWidth, int startY,
                                       Paint headerBg, Paint thPaint, Paint thRightPaint,
                                       Paint thGavePaint, Paint thGotPaint,
                                       int col1, int col2, int col3, int col4, int col5) {
        int headerHeight = 26;
        RectF thRect = new RectF(margin, startY, pageWidth - margin, startY + headerHeight);
        canvas.drawRoundRect(thRect, 4, 4, headerBg);

        int textY = startY + 17;
        canvas.drawText("Date", col1, textY, thPaint);
        canvas.drawText("Note", col2, textY, thPaint);
        canvas.drawText("Gave (Dr)", col3, textY, thGavePaint);
        canvas.drawText("Got (Cr)", col4, textY, thGotPaint);
        canvas.drawText("Balance", col5, textY, thRightPaint);

        return startY + headerHeight;
    }

    private static void drawFooter(Canvas canvas, int pageWidth, int pageHeight, int margin, int pageNum, Paint paint, String profileName) {
        paint.setColor(Color.parseColor("#94A3B8"));
        paint.setTextSize(9);
        String footerText = (profileName != null && !profileName.trim().isEmpty())
                ? "Generated via " + profileName.trim() + " (My Khatha App)"
                : "Generated via My Khatha App";
        canvas.drawText(footerText, margin, pageHeight - margin, paint);
        String pageStr = "Page " + pageNum;
        canvas.drawText(pageStr, pageWidth - margin - paint.measureText(pageStr), pageHeight - margin, paint);
    }
}
