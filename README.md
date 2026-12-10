# SDM (Smart Download Manager)

Floating IDM-style multi-thread downloader for Android 9–15+ with Material 3 Expressive UI and 60–120 FPS live segment visualization.

## Fitur Utama
- **IDM-Style Multi-Thread Engine**: 4–32 koneksi paralel (`HTTP Range`), *Dynamic Work-Stealing* (segmen selesai otomatis memotong segmen aktif terbesar), *Slow-Segment Rescue*, dan *Persistent Pause/Resume*.
- **60–120 FPS Live UI**: Bar multi-segmen dirender langsung via GPU Canvas (`withFrameNanos`) dengan *sliding-window* speed sampler presisi (`MB/s`, `KB/s`, `B/s`).
- **Floating ¼ Layar**: Muncul otomatis di tengah layar, bisa di-*minimize* jadi floating pill, bisa diseret ke bawah untuk menutup overlay sementara unduhan tetap berjalan, serta pengaturan ukuran & tema (Light, Dark, Material Expressive / Dynamic Color + palet warna).
- **Integrasi Browser (Non-Root)**: External downloader intent, Share link, Smart Clipboard + Accessibility helper, Quick Settings Tile, dan Mini WebView Cookie Grabber.
