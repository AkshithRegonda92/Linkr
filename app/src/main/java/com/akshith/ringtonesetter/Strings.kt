package com.akshith.ringtonesetter

import androidx.compose.runtime.compositionLocalOf

enum class Language {
    English, Telugu
}

data class AppStrings(
    val appName: String,
    val sharePrompt: String,
    val downloading: String,
    val startingDownload: String,
    val downloadFailed: String,
    val readingAudio: String,
    val selectedRange: String,
    val preview: String,
    val setAsRingtone: String,
    val setAsNotification: String,
    val setAsAlarm: String,
    val soundSetSuccess: String,
    val allowSettings: String,
    val pickFile: String,
    val playingPreview: String,
    val error: String,
    val total: String,
    val languageName: String
)

val EnglishStrings = AppStrings(
    appName = "Ringtone Maker",
    sharePrompt = "Share a link or file to this app, or pick a file below.",
    downloading = "Downloading…",
    startingDownload = "Starting download…",
    downloadFailed = "Download failed",
    readingAudio = "Reading audio…",
    selectedRange = "Selected",
    preview = "Preview",
    setAsRingtone = "Set as Ringtone",
    setAsNotification = "Set as Notification",
    setAsAlarm = "Set as Alarm",
    soundSetSuccess = "Sound set successfully!",
    allowSettings = "Allow \"Modify system settings\", then tap again.",
    pickFile = "Pick Audio/Video File",
    playingPreview = "Playing preview",
    error = "Error",
    total = "total",
    languageName = "తెలుగు"
)

val TeluguStrings = AppStrings(
    appName = "రింగ్‌టోన్ మేకర్",
    sharePrompt = "ఈ యాప్‌కు లింక్ లేదా ఫైల్‌ను షేర్ చేయండి లేదా కింద ఉన్న ఫైల్‌ను ఎంచుకోండి.",
    downloading = "డౌన్‌లోడ్ అవుతోంది…",
    startingDownload = "డౌన్‌లోడ్ ప్రారంభమవుతోంది…",
    downloadFailed = "డౌన్‌లోడ్ విఫలమైంది",
    readingAudio = "ఆడియోను చదువుతోంది…",
    selectedRange = "ఎంచుకోబడింది",
    preview = "ప్రివ్యూ",
    setAsRingtone = "రింగ్‌టోన్‌గా సెట్ చేయి",
    setAsNotification = "నోటిఫికేషన్‌గా సెట్ చేయి",
    setAsAlarm = "అలారంగా సెట్ చేయి",
    soundSetSuccess = "సౌండ్ విజయవంతంగా సెట్ చేయబడింది!",
    allowSettings = "\"సిస్టమ్ సెట్టింగ్‌లను సవరించు\" అనుమతించి, మళ్ళీ నొక్కండి.",
    pickFile = "ఆడియో/వీడియో ఫైల్‌ను ఎంచుకోండి",
    playingPreview = "ప్రివ్యూ ప్లే అవుతోంది",
    error = "లోపం",
    total = "మొత్తం",
    languageName = "English"
)

val LocalStrings = compositionLocalOf { EnglishStrings }
