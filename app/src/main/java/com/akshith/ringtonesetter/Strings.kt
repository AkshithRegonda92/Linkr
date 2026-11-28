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
    // Trimmer labels
    val start: String,
    val end: String,
    val selected: String,
    val totalDuration: String,
    // Buttons
    val preview: String,
    val pausePreview: String,
    val resumePreview: String,
    val stopPreview: String,
    val setAsRingtone: String,
    val setAsNotification: String,
    val setAsAlarm: String,
    // Name field
    val soundName: String,
    // Status messages
    val processing: String,
    val soundSetSuccess: String,
    val allowSettings: String,
    val pickFile: String,
    val error: String,
    val languageName: String,
    // Recents / History
    val recents: String,
    val tapToUse: String,
    // WhatsApp Statuses
    val waStatusesTitle: String,
    val whatsapp: String,
    val whatsappBusiness: String,
    val grantAccess: String,
    val changeFolder: String,
    val waExplanation: String,
    val refresh: String,
    val back: String,
    val waNoStatuses: String,
    val waFolderNotFound: String,
    val copying: String,
    val waLimitNote: String
)

val EnglishStrings = AppStrings(
    appName             = "Ringtone Maker",
    sharePrompt         = "Share a YouTube/Instagram link or audio file to this app, or pick a file below.",
    downloading         = "Downloading…",
    startingDownload    = "Starting download…",
    downloadFailed      = "Download failed",
    readingAudio        = "Reading audio…",
    start               = "Start",
    end                 = "End",
    selected            = "selected",
    totalDuration       = "Total",
    preview             = "Preview",
    pausePreview        = "Pause",
    resumePreview       = "Resume",
    stopPreview         = "Stop",
    setAsRingtone       = "Set as Ringtone",
    setAsNotification   = "Set as Notification",
    setAsAlarm          = "Set as Alarm",
    soundName           = "Ringtone name",
    processing          = "Saving…",
    soundSetSuccess     = "✓ Sound set successfully!",
    allowSettings       = "Allow \"Modify system settings\", then tap Set again.",
    pickFile            = "Pick Audio / Video File",
    error               = "Error",
    languageName        = "తెలుగు",
    recents             = "Recent Ringtones",
    tapToUse            = "Tap to preview or set",
    waStatusesTitle     = "WhatsApp Statuses",
    whatsapp            = "WhatsApp",
    whatsappBusiness    = "WhatsApp Business",
    grantAccess         = "Grant Access",
    changeFolder        = "Change Folder",
    waExplanation       = "WhatsApp caches viewed status videos in a hidden .Statuses folder. Grant read access to WhatsApp/Media (or .Statuses) once to browse and trim them.",
    refresh             = "Refresh",
    back                = "Back",
    waNoStatuses        = "No statuses found. Open a status in WhatsApp first, then come back and refresh.",
    waFolderNotFound    = "Could not find the .Statuses folder inside the selected directory. Please choose WhatsApp/Media or .Statuses directly.",
    copying             = "Copying…",
    waLimitNote         = "Only viewed video statuses from the last 24 hours appear here."
)

val TeluguStrings = AppStrings(
    appName             = "రింగ్‌టోన్ మేకర్",
    sharePrompt         = "ఈ యాప్‌కు YouTube/Instagram లింక్ లేదా ఆడియో ఫైల్‌ను షేర్ చేయండి లేదా కింద ఫైల్ ఎంచుకోండి.",
    downloading         = "డౌన్‌లోడ్ అవుతోంది…",
    startingDownload    = "డౌన్‌లోడ్ ప్రారంభమవుతోంది…",
    downloadFailed      = "డౌన్‌లోడ్ విఫలమైంది",
    readingAudio        = "ఆడియోను చదువుతోంది…",
    start               = "ప్రారంభం",
    end                 = "ముగింపు",
    selected            = "ఎంచుకోబడింది",
    totalDuration       = "మొత్తం",
    preview             = "ప్రివ్యూ",
    pausePreview        = "పాజ్",
    resumePreview       = "కొనసాగించు",
    stopPreview         = "ఆపు",
    setAsRingtone       = "రింగ్‌టోన్‌గా సెట్ చేయి",
    setAsNotification   = "నోటిఫికేషన్‌గా సెట్ చేయి",
    setAsAlarm          = "అలారంగా సెట్ చేయి",
    soundName           = "రింగ్‌టోన్ పేరు",
    processing          = "సేవ్ అవుతోంది…",
    soundSetSuccess     = "✓ సౌండ్ విజయవంతంగా సెట్ చేయబడింది!",
    allowSettings       = "\"సిస్టమ్ సెట్టింగ్‌లను సవరించు\" అనుమతించి, మళ్ళీ సెట్ చేయండి.",
    pickFile            = "ఆడియో / వీడియో ఫైల్‌ను ఎంచుకోండి",
    error               = "లోపం",
    languageName        = "English",
    recents             = "ఇటీవలి రింగ్‌టోన్‌లు",
    tapToUse            = "ప్రివ్యూ లేదా సెట్ చేయడానికి నొక్కండి",
    waStatusesTitle     = "వాట్సాప్ స్టేటస్‌లు",
    whatsapp            = "వాట్సాప్",
    whatsappBusiness    = "వాట్సాప్ బిజినెస్",
    grantAccess         = "అనుమతి ఇవ్వండి",
    changeFolder        = "ఫోల్డర్ మార్చండి",
    waExplanation       = "వాట్సాప్ మీరు చూసిన స్టేటస్ వీడియోలను దాచిన .Statuses ఫోల్డర్‌లో సేవ్ చేస్తుంది. వాటిని చూడటానికి మరియు ట్రిమ్ చేయడానికి WhatsApp/Media (లేదా .Statuses) ఫోల్డర్‌కు ఒకసారి అనుమతి ఇవ్వండి.",
    refresh             = "రిఫ్రెష్",
    back                = "వెనక్కి",
    waNoStatuses        = "స్టేటస్‌లు ఏవీ కనుగొనబడలేదు. ముందుగా వాట్సాప్‌లో స్టేటస్ చూసి, ఆపై తిరిగి వచ్చి రిఫ్రెష్ చేయండి.",
    waFolderNotFound    = "ఎంచుకున్న ఫోల్డర్‌లో .Statuses ఫోల్డర్ కనుగొనబడలేదు. దయచేసి WhatsApp/Media లేదా .Statuses ఫోల్డర్‌ను ఎంచుకోండి.",
    copying             = "కాపీ అవుతోంది…",
    waLimitNote         = "గత 24 గంటల్లో మీరు చూసిన వీడియో స్టేటస్‌లు మాత్రమే ఇక్కడ కనిపిస్తాయి."
)

val LocalStrings = compositionLocalOf { EnglishStrings }
