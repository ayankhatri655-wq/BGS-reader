# BGS Reader

<p align="center">
  <img src="assets/bgs_reader_logo.jpg" alt="BGS Reader Logo" width="140" />
</p>

An offline-first, memory-efficient Android PDF suite built with **Kotlin**, **Jetpack Compose**, **PDFBox-Android**, **CameraX**, and **ML Kit On-Device OCR**, tuned for **4 GB RAM** devices.

## Key Features
- **PDF Reader**: Continuous vertical, single-page, double-page, horizontal swipe, pinch-to-zoom, fullscreen, keep screen awake, thumbnails, bookmarks, password-protected PDFs.
- **Themes & Invert Colors**: Light, Dark, AMOLED Black, 6 Color Presets + Custom Accent Picker, plus zero-RAM GPU **Classic Invert**, **Smart Dark Invert**, **Warm Sepia**, and **High Contrast** page filters.
- **Multiple Pages per Sheet (N-up)**: 2, 4, 6, 8, 9, 16, or custom grid, portrait/landscape, margins, spacing, borders, sheet numbers, live preview, Save PDF & Print.
- **PDF Editor & Annotations**: Freehand drawing, highlights, underline, rectangle, stamps, undo/redo, save edited PDF.
- **Organiser, Security & Converter**: Merge, Split, Extract pages, Encrypt/Decrypt, Watermark + Bates numbering, Strip metadata, Compress PDF, Images/Text ↔ PDF, PDF → PNG/HTML.
- **Scanner & Offline OCR**: CameraX capture, B&W/Grayscale/Shadow Cleanup filters, ML Kit text recognition, Searchable PDF export.
- **Study & Productivity**: Focus Pomodoro timer, categorized study notes (Important, Exam, Revision, Doubt), Markdown revision export, Text-to-Speech Read Aloud.
- **Private Vault & App Lock**: PIN-protected app lock and private document vault.

## Build
Pushing to `main` triggers `.github/workflows/android.yml`, which builds `BGS-Reader-debug-apk` and runs unit tests.
