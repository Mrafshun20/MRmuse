package com.example.data

import android.net.Uri
import com.example.data.local.MuseDao
import com.example.data.local.RunHistoryEntity
import com.example.data.local.SavedMissionEntity
import com.example.data.local.SiteCredentialEntity
import com.example.security.VaultCrypto
import kotlinx.coroutines.flow.Flow

class MuseRepository(private val dao: MuseDao) {

    val credentials: Flow<List<SiteCredentialEntity>> = dao.observeCredentials()
    val missions: Flow<List<SavedMissionEntity>> = dao.observeMissions()
    val runHistory: Flow<List<RunHistoryEntity>> = dao.observeRunHistory()

    suspend fun seedDefaultMissionsIfEmpty() {
        if (dao.countMissions() > 0) return
        val defaults = listOf(
            SavedMissionEntity(
                title = "ورود و بررسی مخازن GitHub",
                prompt = "به github.com/login برو، با حساب ذخیره‌شده در خزانه وارد شو و لیست آخرین مخازن یا اعلان‌های من را خلاصه کن.",
                startUrl = "https://github.com/login",
                category = "ورود و حساب کاربری",
                isPreset = true
            ),
            SavedMissionEntity(
                title = "جستجو و مقایسه در ویکی‌پدیا",
                prompt = "در ویکی‌پدیا درباره هوش مصنوعی عامل‌گرا (Agentic AI) جستجو کن، صفحه اصلی را باز کن و ۵ نکته کلیدی آن را به فارسی خلاصه کن.",
                startUrl = "https://en.wikipedia.org",
                category = "تحقیق وب",
                isPreset = true
            ),
            SavedMissionEntity(
                title = "تست لاگین و پرکردن فرم تمرینی",
                prompt = "وارد سایت the-internet.herokuapp.com/login شو، نام کاربری tomsmith و رمز SuperSecretPassword! را وارد کن، روی دکمه Login کلیک کن و پیام نتیجه صفحه را گزارش بده.",
                startUrl = "https://the-internet.herokuapp.com/login",
                category = "مانور فرم و لاگین",
                isPreset = true
            ),
            SavedMissionEntity(
                title = "استخراج اخبار داغ Hacker News",
                prompt = "وارد news.ycombinator.com شو، ۵ خبر اول صفحه را بخوان، موضوع هر کدام را به فارسی ترجمه و خلاصه کن.",
                startUrl = "https://news.ycombinator.com",
                category = "استخراج داده",
                isPreset = true
            ),
            SavedMissionEntity(
                title = "بررسی قیمت در ترب",
                prompt = "وارد torob.com شو، برای «گوشی سامسونگ گلکسی A07» جستجو کن، ارزان‌ترین فروشنده‌ها و قیمت‌ها را پیدا کن و ۵ پیشنهاد اول را به فارسی خلاصه کن.",
                startUrl = "https://torob.com",
                category = "پایش قیمت",
                isPreset = true
            ),
            SavedMissionEntity(
                title = "مقایسه قیمت در دیجی‌کالا",
                prompt = "وارد digikala.com شو، برای «هدفون بلوتوثی» جستجو کن، ۵ محصول اول را با قیمت و امتیاز بخوان و به فارسی مقایسه کن.",
                startUrl = "https://www.digikala.com",
                category = "پایش قیمت",
                isPreset = true
            )
        )
        dao.insertMissions(defaults)
    }

    suspend fun saveCredential(
        siteName: String,
        domain: String,
        loginUrl: String,
        username: String,
        plainPassword: String
    ) {
        val cleanDomain = normalizeDomain(domain.ifBlank { loginUrl })
        val cleanLoginUrl = when {
            loginUrl.isNotBlank() -> ensureHttps(loginUrl.trim())
            cleanDomain.isNotBlank() -> "https://$cleanDomain"
            else -> ""
        }
        val encrypted = VaultCrypto.encrypt(plainPassword)
        dao.upsertCredential(
            SiteCredentialEntity(
                siteName = siteName.trim().ifBlank { cleanDomain },
                domain = cleanDomain,
                loginUrl = cleanLoginUrl,
                username = username.trim(),
                encryptedPassword = encrypted
            )
        )
    }

    suspend fun deleteCredential(id: Long) {
        dao.deleteCredential(id)
    }

    suspend fun getAllCredentialsOnce(): List<SiteCredentialEntity> = dao.getAllCredentialsOnce()

    suspend fun findMatchingCredential(urlOrDomain: String): SiteCredentialEntity? {
        val targetHost = normalizeDomain(urlOrDomain)
        if (targetHost.isBlank()) return null
        val all = dao.getAllCredentialsOnce()
        return all.firstOrNull { cred ->
            val credHost = normalizeDomain(cred.domain)
            credHost.isNotBlank() && (
                targetHost == credHost ||
                    targetHost.endsWith(".$credHost") ||
                    credHost.endsWith(".$targetHost")
                )
        }
    }

    fun decryptPassword(credential: SiteCredentialEntity): String {
        return VaultCrypto.decrypt(credential.encryptedPassword)
    }

    suspend fun saveMission(
        title: String,
        prompt: String,
        startUrl: String,
        category: String = "مأموریت سفارشی"
    ) {
        dao.insertMission(
            SavedMissionEntity(
                title = title.trim(),
                prompt = prompt.trim(),
                startUrl = if (startUrl.isBlank()) "" else ensureHttps(startUrl.trim()),
                category = category,
                isPreset = false
            )
        )
    }

    suspend fun deleteMission(id: Long) {
        dao.deleteMission(id)
    }

    suspend fun logRunHistory(
        goal: String,
        startUrl: String,
        finalUrl: String,
        status: String,
        summary: String,
        stepCount: Int
    ) {
        dao.insertRunHistory(
            RunHistoryEntity(
                goal = goal,
                startUrl = startUrl,
                finalUrl = finalUrl,
                status = status,
                summary = summary,
                stepCount = stepCount
            )
        )
    }

    suspend fun deleteRunHistory(id: Long) {
        dao.deleteRunHistory(id)
    }

    companion object {
        fun normalizeDomain(input: String): String {
            val trimmed = input.trim().lowercase()
            if (trimmed.isBlank()) return ""
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val host = runCatching { Uri.parse(withScheme).host }.getOrNull()
                ?: trimmed.substringBefore("/").substringBefore("?")
            return host.removePrefix("www.")
        }

        fun ensureHttps(url: String): String {
            val trimmed = url.trim()
            return when {
                trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                else -> "https://$trimmed"
            }
        }
    }
}
