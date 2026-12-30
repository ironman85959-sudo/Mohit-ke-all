package com.example.util

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App ki apni language setting. Key = code me likha English text. */
object AppLang {
    val options = listOf(
        "en" to "English", "hi" to "हिन्दी", "hing" to "Hinglish",
        "es" to "Español", "id" to "Indonesia", "bn" to "বাংলা",
        "fr" to "Français", "pt" to "Português", "de" to "Deutsch",
        "ar" to "العربية", "ru" to "Русский", "ur" to "اردو",
        "ta" to "தமிழ்", "te" to "తెలుగు", "mr" to "मराठी", "ja" to "日本語"
    )
    var code by mutableStateOf("en")
        private set

    /** false until the person picks a language on the first screen. */
    var chosen by mutableStateOf(true)
        private set

    private fun store(context: Context) = context.getSharedPreferences("app_lang", Context.MODE_PRIVATE)

    fun load(context: Context) {
        chosen = store(context).getBoolean("picked", false)
        code = store(context).getString("code", null)
            ?: java.util.Locale.getDefault().language.takeIf { d -> options.any { it.first == d } }
            ?: "en"
        AutoText.use(context.applicationContext, code)
    }

    fun set(context: Context, value: String) {
        code = value
        chosen = true
        store(context).edit().putString("code", value).apply()
        AutoText.use(context.applicationContext, value)
    }

    /** Keep the picker open after a tap, until Continue is pressed. */
    fun hold() {
        chosen = false
    }

    fun confirm(context: Context) {
        chosen = true
        store(context).edit().putString("code", code).putBoolean("picked", true).apply()
    }
}

private val order = listOf("hi", "hing", "es", "id", "bn")

fun tr(key: String): String {
    val code = AppLang.code
    if (code == "en") return key
    val index = order.indexOf(code)
    val fromTable = if (index < 0) null else table[key]?.get(index)
    return fromTable ?: AutoText.lookup(key) ?: key
}

private val table: Map<String, Array<String>> = mapOf(
    "Cut and layers" to arrayOf("कट और लेयर", "Cut aur layers", "Cortes y capas", "Potong dan layer", "কাট ও লেয়ার"),
    "Effects and colour" to arrayOf("इफ़ेक्ट और रंग", "Effects aur colour", "Efectos y color", "Efek dan warna", "ইফেক্ট ও রং"),
    "Sound" to arrayOf("साउंड", "Sound", "Sonido", "Suara", "সাউন্ড"),
    "Background upload" to arrayOf("बैकग्राउंड अपलोड", "Background upload", "Subida en segundo plano", "Unggah di latar", "ব্যাকগ্রাউন্ড আপলোড"),
    "Reel Studio" to arrayOf("रील स्टूडियो", "Reel Studio", "Estudio de reels", "Studio Reel", "রিল স্টুডিও"),
    "Shoot, edit and post reels in one place." to arrayOf("एक ही जगह रील बनाएं, एडिट करें और डालें।", "Ek hi jagah reel banao, edit karo, daalo.", "Crea, edita y publica reels en un solo lugar.", "Rekam, edit, dan unggah reel di satu tempat.", "এক জায়গায় রিল বানান, এডিট করুন, পোস্ট করুন।"),
    "Photo posts" to arrayOf("फ़ोटो पोस्ट", "Photo posts", "Fotos", "Foto", "ছবি পোস্ট"),
    "Polls" to arrayOf("पोल", "Polls", "Encuestas", "Polling", "পোল"),
    "24 hour stories" to arrayOf("24 घंटे की स्टोरी", "24 ghante ki story", "Historias de 24 horas", "Cerita 24 jam", "২৪ ঘণ্টার স্টোরি"),
    "Close friends" to arrayOf("करीबी दोस्त", "Close friends", "Mejores amigos", "Teman dekat", "ঘনিষ্ঠ বন্ধু"),
    "Posts and stories" to arrayOf("पोस्ट और स्टोरी", "Posts aur stories", "Publicaciones e historias", "Postingan dan cerita", "পোস্ট ও স্টোরি"),
    "Show your day to friends." to arrayOf("अपना दिन दोस्तों को दिखाएं।", "Apna din dosto ko dikhao.", "Muestra tu día a tus amigos.", "Tunjukkan harimu ke teman.", "বন্ধুদের আপনার দিন দেখান।"),
    "Audio calls" to arrayOf("ऑडियो कॉल", "Audio call", "Llamadas", "Panggilan suara", "অডিও কল"),
    "Video calls" to arrayOf("वीडियो कॉल", "Video call", "Videollamadas", "Panggilan video", "ভিডিও কল"),
    "Voice messages" to arrayOf("वॉइस मैसेज", "Voice message", "Mensajes de voz", "Pesan suara", "ভয়েস মেসেজ"),
    "Go live" to arrayOf("लाइव आएं", "Live aao", "En directo", "Siaran langsung", "লাইভে আসুন"),
    "Chat, calls and live" to arrayOf("चैट, कॉल और लाइव", "Chat, call aur live", "Chat, llamadas y en vivo", "Obrolan, panggilan, dan live", "চ্যাট, কল ও লাইভ"),
    "Stay close to your people." to arrayOf("अपनों से जुड़े रहें।", "Apno se jude raho.", "Mantente cerca de los tuyos.", "Tetap dekat dengan orang terdekat.", "আপনজনের কাছে থাকুন।"),
    "Set a goal" to arrayOf("लक्ष्य रखें", "Goal rakho", "Fija una meta", "Tetapkan tujuan", "লক্ষ্য ঠিক করুন"),
    "Post progress" to arrayOf("प्रगति डालें", "Progress daalo", "Publica avances", "Bagikan progres", "অগ্রগতি দিন"),
    "Get support" to arrayOf("सपोर्ट पाएं", "Support pao", "Recibe apoyo", "Dapat dukungan", "সমর্থন পান"),
    "Daily streak" to arrayOf("रोज़ की स्ट्रीक", "Daily streak", "Racha diaria", "Streak harian", "দৈনিক স্ট্রিক"),
    "Share a goal and let people cheer you on." to arrayOf("अपना सपना बताएं, लोग हौसला बढ़ाएंगे।", "Apna sapna share karo, log cheer karenge.", "Comparte una meta y recibe ánimos.", "Bagikan tujuanmu dan dapatkan dukungan.", "লক্ষ্য শেয়ার করুন, সবাই উৎসাহ দেবে।"),
    "Offline games" to arrayOf("ऑफ़लाइन गेम", "Offline games", "Juegos sin conexión", "Game offline", "অফলাইন গেম"),
    "Leaderboard" to arrayOf("लीडरबोर्ड", "Leaderboard", "Clasificación", "Peringkat", "লিডারবোর্ড"),
    "Win coins" to arrayOf("कॉइन जीतें", "Coins jeeto", "Gana monedas", "Dapatkan koin", "কয়েন জিতুন"),
    "Winner badge" to arrayOf("विनर बैज", "Winner badge", "Insignia de ganador", "Lencana juara", "বিজয়ী ব্যাজ"),
    "Arcade" to arrayOf("आर्केड", "Arcade", "Arcade", "Arkade", "আর্কেড"),
    "Play games and climb the monthly leaderboard." to arrayOf("गेम खेलें और मासिक लीडरबोर्ड में ऊपर आएं।", "Game khelo aur monthly leaderboard me upar aao.", "Juega y sube en la clasificación mensual.", "Main game dan naik di papan peringkat bulanan.", "গেম খেলুন, মাসিক লিডারবোর্ডে উঠুন।"),
    "Art banners" to arrayOf("आर्ट बैनर", "Art banner", "Banners artísticos", "Banner seni", "আর্ট ব্যানার"),
    "Themes" to arrayOf("थीम", "Themes", "Temas", "Tema", "থিম"),
    "Fonts" to arrayOf("फ़ॉन्ट", "Fonts", "Fuentes", "Font", "ফন্ট"),
    "Chat wallpapers" to arrayOf("चैट वॉलपेपर", "Chat wallpaper", "Fondos de chat", "Wallpaper obrolan", "চ্যাট ওয়ালপেপার"),
    "Make it yours" to arrayOf("इसे अपना बनाएं", "Apna bana lo", "Hazlo tuyo", "Jadikan milikmu", "নিজের মতো সাজান"),
    "Banners, themes and fonts for your profile and app." to arrayOf("प्रोफ़ाइल और ऐप के लिए बैनर, थीम और फ़ॉन्ट।", "Profile aur app ke liye banner, theme aur font.", "Banners, temas y fuentes para tu perfil y la app.", "Banner, tema, dan font untuk profil dan aplikasi.", "প্রোফাইল ও অ্যাপের জন্য ব্যানার, থিম আর ফন্ট।"),
    "Airdrops" to arrayOf("एयरड्रॉप", "Airdrop", "Airdrops", "Airdrop", "এয়ারড্রপ"),
    "Daily tasks" to arrayOf("रोज़ के टास्क", "Roz ke tasks", "Tareas diarias", "Tugas harian", "দৈনিক টাস্ক"),
    "Invite friends" to arrayOf("दोस्त बुलाएं", "Dost bulao", "Invita amigos", "Undang teman", "বন্ধু ডাকুন"),
    "Send gifts" to arrayOf("गिफ़्ट भेजें", "Gift bhejo", "Envía regalos", "Kirim hadiah", "উপহার পাঠান"),
    "Airdrops and rewards" to arrayOf("एयरड्रॉप और इनाम", "Airdrop aur inaam", "Airdrops y premios", "Airdrop dan hadiah", "এয়ারড্রপ ও পুরস্কার"),
    "Special drops can land right in your account." to arrayOf("ख़ास ड्रॉप सीधे आपके खाते में आ सकता है।", "Khaas drop seedha aapke account me gir sakta hai.", "Pueden caer regalos especiales en tu cuenta.", "Hadiah khusus bisa jatuh ke akunmu.", "বিশেষ ড্রপ সরাসরি আপনার অ্যাকাউন্টে আসতে পারে।"),
    "App and chat PIN" to arrayOf("ऐप और चैट पिन", "App aur chat PIN", "PIN de app y chat", "PIN aplikasi dan obrolan", "অ্যাপ ও চ্যাট পিন"),
    "Private account" to arrayOf("प्राइवेट अकाउंट", "Private account", "Cuenta privada", "Akun privat", "প্রাইভেট অ্যাকাউন্ট"),
    "Block and report" to arrayOf("ब्लॉक और रिपोर्ट", "Block aur report", "Bloquear y reportar", "Blokir dan lapor", "ব্লক ও রিপোর্ট"),
    "Your language" to arrayOf("आपकी भाषा", "Apni language", "Tu idioma", "Bahasamu", "আপনার ভাষা"),
    "Your space, your rules" to arrayOf("आपकी जगह, आपके नियम", "Aapki jagah, aapke niyam", "Tu espacio, tus reglas", "Ruangmu, aturanmu", "আপনার জায়গা, আপনার নিয়ম"),
    "You decide who sees you." to arrayOf("कौन देखे, यह आप तय करें।", "Kaun dekhe, ye aap tay karo.", "Tú decides quién te ve.", "Kamu yang menentukan siapa melihatmu.", "কে দেখবে তা আপনিই ঠিক করবেন।"),
    "Skip" to arrayOf("छोड़ें", "Skip", "Omitir", "Lewati", "বাদ দিন"),
    "Next" to arrayOf("आगे", "Aage", "Siguiente", "Lanjut", "পরবর্তী"),
    "Get started" to arrayOf("शुरू करें", "Shuru karo", "Empezar", "Mulai", "শুরু করুন"),
    "Everything in one app" to arrayOf("सब कुछ एक ऐप में", "Sab kuch ek app me", "Todo en una app", "Semua dalam satu aplikasi", "সব এক অ্যাপে"),
    "Tap any tile to see it again." to arrayOf("दोबारा देखने के लिए टाइल दबाएं।", "Dobara dekhne ke liye tile dabao.", "Toca una tarjeta para verla otra vez.", "Ketuk kartu untuk melihat lagi.", "আবার দেখতে টাইল চাপুন।"),
    "Create. Play. Share." to arrayOf("बनाएं। खेलें। शेयर करें।", "Banao. Khelo. Share karo.", "Crea. Juega. Comparte.", "Buat. Main. Bagikan.", "বানান। খেলুন। শেয়ার করুন।"),
    "Birthday (DD-MM)" to arrayOf("जन्मदिन (DD-MM)", "Birthday (DD-MM)", "Cumpleaños (DD-MM)", "Ulang tahun (DD-MM)", "জন্মদিন (DD-MM)"),
    "Birthday today!" to arrayOf("आज जन्मदिन है!", "Aaj birthday hai!", "¡Hoy es su cumpleaños!", "Hari ini ulang tahun!", "আজ জন্মদিন!"),
    "Uploading reel… keep the app open" to arrayOf("रील अपलोड हो रही है… ऐप खुला रखें", "Reel upload ho rahi hai… app khula rakho", "Subiendo reel… no cierres la app", "Mengunggah reel… biarkan aplikasi terbuka", "রিল আপলোড হচ্ছে… অ্যাপ খোলা রাখুন"),
    "Reel upload failed" to arrayOf("रील अपलोड नहीं हुई", "Reel upload fail hui", "Error al subir el reel", "Gagal mengunggah reel", "রিল আপলোড হয়নি"),
    "Retry" to arrayOf("फिर कोशिश करें", "Dobara karo", "Reintentar", "Coba lagi", "আবার চেষ্টা করুন"),
    "Upload reel" to arrayOf("रील अपलोड करें", "Reel upload karo", "Subir reel", "Unggah reel", "রিল আপলোড"),
    "New post" to arrayOf("नई पोस्ट", "Nayi post", "Nueva publicación", "Postingan baru", "নতুন পোস্ট"),
    "People you may know" to arrayOf("आप इन्हें जानते होंगे", "Aap inhe jaante ho", "Personas que quizá conozcas", "Orang yang mungkin Anda kenal", "যাদের আপনি চিনতে পারেন"),
    "mutual" to arrayOf("साझा दोस्त", "mutual", "en común", "teman bersama", "মিউচুয়াল"),
    "Follows you" to arrayOf("आपको फ़ॉलो करते हैं", "Aapko follow karte hain", "Te sigue", "Mengikuti Anda", "আপনাকে ফলো করে"),
    "Follow" to arrayOf("फ़ॉलो करें", "Follow karo", "Seguir", "Ikuti", "ফলো করুন"),
    "Requested" to arrayOf("अनुरोध भेजा", "Request bheji", "Solicitado", "Diminta", "অনুরোধ পাঠানো"),
    "Search messages" to arrayOf("मैसेज खोजें", "Message dhoondo", "Buscar mensajes", "Cari pesan", "মেসেজ খুঁজুন"),
    "No messages found" to arrayOf("कोई मैसेज नहीं मिला", "Koi message nahi mila", "No se encontraron mensajes", "Pesan tidak ditemukan", "কোনো মেসেজ পাওয়া যায়নি"),
    "Real friends. Dreams. Stories. No bots." to arrayOf("असली दोस्त। सपने। स्टोरीज़। कोई बॉट नहीं।", "Asli dost. Sapne. Stories. Koi bot nahi.", "Amigos reales. Sueños. Historias. Sin bots.", "Teman asli. Impian. Cerita. Tanpa bot.", "আসল বন্ধু। স্বপ্ন। স্টোরি। কোনো বট নেই।"),
    "Signing in…" to arrayOf("साइन इन हो रहा है…", "Sign in ho raha hai…", "Iniciando sesión…", "Sedang masuk…", "সাইন ইন হচ্ছে…"),
    "Continue with Google" to arrayOf("Google से जारी रखें", "Google se aage badho", "Continuar con Google", "Lanjutkan dengan Google", "Google দিয়ে চালিয়ে যান"),
    "Feed" to arrayOf("फ़ीड", "Feed", "Inicio", "Beranda", "ফিড"),
    "Reels" to arrayOf("रील्स", "Reels", "Reels", "Reels", "রিলস"),
    "Dreams" to arrayOf("सपने", "Sapne", "Sueños", "Impian", "স্বপ্ন"),
    "Chat" to arrayOf("चैट", "Chat", "Chat", "Obrolan", "চ্যাট"),
    "Explore" to arrayOf("खोजें", "Explore karo", "Explorar", "Jelajahi", "এক্সপ্লোর"),
    "Profile" to arrayOf("प्रोफ़ाइल", "Profile", "Perfil", "Profil", "প্রোফাইল"),
    "I confirm I am at least 10 years old" to arrayOf("मैं पुष्टि करता हूँ कि मेरी उम्र कम से कम 10 साल है", "Main confirm karta hoon ki meri umar kam se kam 10 saal hai", "Confirmo que tengo al menos 10 años", "Saya menyatakan usia saya minimal 10 tahun", "আমি নিশ্চিত করছি যে আমার বয়স কমপক্ষে ১০ বছর"),
    "Username" to arrayOf("यूज़रनेम", "Username", "Usuario", "Nama pengguna", "ইউজারনেম"),
    "Email" to arrayOf("ईमेल", "Email", "Correo", "Email", "ইমেল"),
    "Password" to arrayOf("पासवर्ड", "Password", "Contraseña", "Kata sandi", "পাসওয়ার্ড"),
    "Forgot password?" to arrayOf("पासवर्ड भूल गए?", "Password bhool gaye?", "¿Olvidaste tu contraseña?", "Lupa kata sandi?", "পাসওয়ার্ড ভুলে গেছেন?"),
    "Settings" to arrayOf("सेटिंग्स", "Settings", "Ajustes", "Pengaturan", "সেটিংস"),
    "Appearance & Data" to arrayOf("दिखावट और डेटा", "Look aur data", "Apariencia y datos", "Tampilan & data", "চেহারা ও ডেটা"),
    "System" to arrayOf("सिस्टम", "System", "Sistema", "Sistem", "সিস্টেম"),
    "Light" to arrayOf("लाइट", "Light", "Claro", "Terang", "লাইট"),
    "Dark" to arrayOf("डार्क", "Dark", "Oscuro", "Gelap", "ডার্ক"),
    "Data Saver Mode" to arrayOf("डेटा सेवर मोड", "Data bachao mode", "Ahorro de datos", "Mode hemat data", "ডেটা সেভার মোড"),
    "Lower upload photo quality" to arrayOf("कम क्वालिटी में फ़ोटो अपलोड करें", "Kam quality mein photo upload", "Subir fotos con menor calidad", "Unggah foto kualitas rendah", "কম মানে ছবি আপলোড"),
    "Privacy & Messaging" to arrayOf("प्राइवेसी और मैसेज", "Privacy aur messages", "Privacidad y mensajes", "Privasi & pesan", "গোপনীয়তা ও মেসেজ"),
    "Who can message me:" to arrayOf("मुझे कौन मैसेज कर सकता है:", "Mujhe kaun message kar sakta hai:", "Quién puede escribirme:", "Siapa yang boleh mengirimi saya pesan:", "কে আমাকে মেসেজ করতে পারবে:"),
    "Show Active Online Status" to arrayOf("ऑनलाइन स्थिति दिखाएँ", "Online status dikhao", "Mostrar estado en línea", "Tampilkan status online", "অনলাইন স্ট্যাটাস দেখান"),
    "Enable Activity Alerts" to arrayOf("गतिविधि अलर्ट चालू करें", "Activity alerts on karo", "Activar alertas de actividad", "Aktifkan notifikasi aktivitas", "অ্যাক্টিভিটি অ্যালার্ট চালু করুন"),
    "Safety & Lists" to arrayOf("सुरक्षा और सूचियाँ", "Safety aur lists", "Seguridad y listas", "Keamanan & daftar", "নিরাপত্তা ও তালিকা"),
    "Offline Arcade Games" to arrayOf("ऑफ़लाइन गेम्स", "Offline games", "Juegos sin conexión", "Game offline", "অফলাইন গেম"),
    "Play Offline Arcade Games" to arrayOf("ऑफ़लाइन गेम खेलें", "Offline games khelo", "Jugar sin conexión", "Main game offline", "অফলাইন গেম খেলুন"),
    "Log Out" to arrayOf("लॉग आउट", "Log out", "Cerrar sesión", "Keluar", "লগ আউট"),
    "Delete Account" to arrayOf("अकाउंट हटाएँ", "Account delete karo", "Eliminar cuenta", "Hapus akun", "অ্যাকাউন্ট মুছুন"),
    "Delete Account?" to arrayOf("अकाउंट हटाएँ?", "Account delete karein?", "¿Eliminar cuenta?", "Hapus akun?", "অ্যাকাউন্ট মুছবেন?"),
    "This deletes your Filtrom profile and signs you out." to arrayOf("इससे आपकी Filtrom प्रोफ़ाइल हट जाएगी और आप साइन आउट हो जाएँगे।", "Isse aapki Filtrom profile delete hogi aur aap sign out ho jaoge.", "Esto elimina tu perfil de Filtrom y cierra tu sesión.", "Ini menghapus profil Filtrom Anda dan mengeluarkan Anda.", "এতে আপনার Filtrom প্রোফাইল মুছে যাবে এবং সাইন আউট হবে।"),
    "Edit" to arrayOf("बदलें", "Edit", "Editar", "Ubah", "এডিট"),
    "Edit Profile" to arrayOf("प्रोफ़ाइल बदलें", "Profile edit karo", "Editar perfil", "Ubah profil", "প্রোফাইল এডিট"),
    "Bio" to arrayOf("बायो", "Bio", "Biografía", "Bio", "বায়ো"),
    "Private Account" to arrayOf("निजी अकाउंट", "Private account", "Cuenta privada", "Akun privat", "প্রাইভেট অ্যাকাউন্ট"),
    "Save" to arrayOf("सहेजें", "Save karo", "Guardar", "Simpan", "সেভ"),
    "Cancel" to arrayOf("रद्द करें", "Cancel", "Cancelar", "Batal", "বাতিল"),
    "Done" to arrayOf("हो गया", "Ho gaya", "Listo", "Selesai", "হয়ে গেছে"),
    "Close" to arrayOf("बंद करें", "Band karo", "Cerrar", "Tutup", "বন্ধ"),
    "Delete" to arrayOf("हटाएँ", "Delete karo", "Eliminar", "Hapus", "মুছুন"),
    "Add" to arrayOf("जोड़ें", "Add karo", "Añadir", "Tambah", "যোগ করুন"),
    "Remove" to arrayOf("हटाएँ", "Hatao", "Quitar", "Hapus", "সরান"),
    "Restore" to arrayOf("वापस लाएँ", "Wapas lao", "Restaurar", "Pulihkan", "ফিরিয়ে আনুন"),
    "Share" to arrayOf("शेयर करें", "Share karo", "Compartir", "Bagikan", "শেয়ার"),
    "Copy Link" to arrayOf("लिंक कॉपी करें", "Link copy karo", "Copiar enlace", "Salin tautan", "লিংক কপি"),
    "Invite to Filtrom" to arrayOf("Filtrom पर बुलाएँ", "Filtrom par bulao", "Invitar a Filtrom", "Undang ke Filtrom", "Filtrom-এ আমন্ত্রণ"),
    "Message" to arrayOf("मैसेज", "Message", "Mensaje", "Pesan", "মেসেজ"),
    "Saved" to arrayOf("सेव किए गए", "Saved", "Guardados", "Tersimpan", "সেভ করা"),
    "All Saved" to arrayOf("सभी सेव किए गए", "Sab saved", "Todo guardado", "Semua tersimpan", "সব সেভ করা"),
    "Insights" to arrayOf("आँकड़े", "Insights", "Estadísticas", "Wawasan", "ইনসাইট"),
    "Creator Insights" to arrayOf("क्रिएटर आँकड़े", "Creator insights", "Estadísticas del creador", "Wawasan kreator", "ক্রিয়েটর ইনসাইট"),
    "7-Day Engagement Trend" to arrayOf("7 दिन का रुझान", "7 din ka trend", "Tendencia de 7 días", "Tren 7 hari", "৭ দিনের প্রবণতা"),
    "This account is private" to arrayOf("यह अकाउंट निजी है", "Ye account private hai", "Esta cuenta es privada", "Akun ini privat", "এই অ্যাকাউন্টটি প্রাইভেট"),
    "Restrict comments" to arrayOf("कमेंट सीमित करें", "Comments limit karo", "Restringir comentarios", "Batasi komentar", "কমেন্ট সীমিত করুন"),
    "Report user" to arrayOf("यूज़र की शिकायत करें", "User report karo", "Denunciar usuario", "Laporkan pengguna", "ইউজার রিপোর্ট করুন"),
    "Hidden Comment Words" to arrayOf("छिपाए जाने वाले शब्द", "Chhupane wale words", "Palabras ocultas", "Kata tersembunyi", "লুকানো শব্দ"),
    "Word to block" to arrayOf("ब्लॉक करने का शब्द", "Block karne wala word", "Palabra a bloquear", "Kata yang diblokir", "ব্লক করার শব্দ"),
    "Archived Posts" to arrayOf("आर्काइव पोस्ट", "Archived posts", "Publicaciones archivadas", "Postingan diarsipkan", "আর্কাইভ পোস্ট"),
    "No archived posts." to arrayOf("कोई आर्काइव पोस्ट नहीं।", "Koi archived post nahi.", "No hay publicaciones archivadas.", "Tidak ada arsip.", "কোনো আর্কাইভ পোস্ট নেই।"),
    "Language" to arrayOf("भाषा", "Bhasha", "Idioma", "Bahasa", "ভাষা")
)

/** Toast/error/message: Hinglish sirf tab jab app ki language Hinglish ya Hindi ho, warna English. */
fun L(english: String, hinglish: String): String =
    if (AppLang.code == "hing") hinglish else tr(english)
