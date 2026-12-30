package com.example.util

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App ki apni language setting. Key = code me likha English text. */
object AppLang {
    val options = listOf(
        "en" to "English", "hi" to "हिन्दी", "hing" to "Hinglish",
        "es" to "Español", "id" to "Indonesia", "bn" to "বাংলা"
    )
    var code by mutableStateOf("en")
        private set

    private fun store(context: Context) = context.getSharedPreferences("app_lang", Context.MODE_PRIVATE)

    fun load(context: Context) {
        code = store(context).getString("code", null)
            ?: java.util.Locale.getDefault().language.takeIf { d -> options.any { it.first == d } }
            ?: "en"
    }

    fun set(context: Context, value: String) {
        code = value
        store(context).edit().putString("code", value).apply()
    }
}

private val order = listOf("hi", "hing", "es", "id", "bn")

fun tr(key: String): String {
    val index = order.indexOf(AppLang.code)
    return if (index < 0) key else table[key]?.get(index) ?: key
}

private val table: Map<String, Array<String>> = mapOf(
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
    when (AppLang.code) {
        "hing" -> hinglish
        "hi" -> table[english]?.get(0) ?: hinglish
        else -> tr(english)
    }
