package com.ducato.launcher.model

enum class TileSize(val colSpan: Int, val rowSpan: Int, val label: String) {
    SMALL(1, 1, "Малая (1x1)"),
    MEDIUM(2, 2, "Средняя (2x2)"),
    WIDE(4, 2, "Широкая (4x2)")
}

enum class TileSortMode(val title: String) {
    MANUAL("Вручную"),
    BY_SIZE("По размеру"),
    BY_DATE_ADDED("По дате добавления"),
    ALPHABETICAL("По алфавиту (А–Я)"),
    MOST_USED("По частоте запуска"),
    BY_COLOR("По цвету")
}

enum class WallpaperStyle(val title: String) {
    SOLID_DARK("Студия (Tesla)"),
    CUSTOM_GRADIENT("Градиент (3 цвета)"),
    ALPINE_DUSK("Альпы (Rivian)"),
    MINIMAL_LINES("Топография"),
    MINIMAL_SQUARES("Сетка студии"),
    MINIMAL_RHOMBS("Карбон"),
    MINIMAL_STARS("Ночной кемпер"),
    CUSTOM_IMAGE("Фото из галереи")
}

enum class VehicleViewMode(val title: String) {
    INTERACTIVE_3D("3D-модель 360° без текстур"),
    STUDIO_PHOTO("Полу-3D студия (120 FPS)")
}

data class MetroTile(
    val id: String,
    val packageName: String,
    val customLabel: String,
    val size: TileSize = TileSize.MEDIUM,
    val colorHex: Long = 0xFFE8A838,
    val customIconUri: String? = null,
    val addedTimestamp: Long = System.currentTimeMillis(),
    val launchCount: Int = 0,
    val orderIndex: Int = 0,
    val isWidget: Boolean = false,
    val appWidgetId: Int = -1
)

enum class ServicePartType(
    val id: String,
    val title: String,
    val defaultIntervalKm: Int,
    val highlightColorHex: Long
) {
    ENGINE_OIL("engine_oil", "Масло ДВС", 10_000, 0xFFFACC15),
    TIMING_BELT("timing_belt", "Ремень ГРМ", 100_000, 0xFFF59E0B),
    COOLANT("coolant", "Антифриз", 100_000, 0xFFFF4FA3),
    GEARBOX_OIL("gearbox_oil", "Масло КПП", 100_000, 0xFFFACC15),
    POWER_STEERING("power_steering", "Масло ГУР", 80_000, 0xFFFACC15),
    GLOW_PLUGS("glow_plugs", "Свечи накала", 100_000, 0xFFF97316),
    SHOCKS("shocks", "Амортизаторы", 80_000, 0xFF38BDF8),
    SPRINGS("springs", "Пружины", 120_000, 0xFF34D399),
    LIGHTS("lights", "Лампы / Свет", 0, 0xFFFDE047),
    TECH_INSPECTION("inspection", "Техосмотр (ТО)", 0, 0xFFA855F7)
}

data class ServiceRecord(
    val part: ServicePartType,
    val lastChangedDate: String = "Не указано",
    val lastChangedMileageKm: Int = 0,
    val nextChangeMileageKm: Int = 0,
    val notes: String = ""
)

enum class ObdPid(
    val command: String,
    val shortLabel: String,
    val unit: String
) {
    COOLANT_TEMP("0105", "ОЖ", "°C"),
    OIL_TEMP("015C", "Масло", "°C"),
    INTAKE_TEMP("010F", "Впуск", "°C"),
    FUEL_LITERS("012F", "Бак", "л"),
    RPM("010C", "Обор.", "rpm"),
    BOOST_KPA("010B", "Наддув", "бар"),
    BATTERY_VOLT("ATRV", "АКБ", "В"),
    ENGINE_LOAD("0104", "Нагр.", "%")
}

data class LauncherSettings(
    val vehicleViewMode: VehicleViewMode = VehicleViewMode.INTERACTIVE_3D,
    val migratedToClay3d: Boolean = true,
    val showQuickControls: Boolean = true,
    val quickControlsInitialized: Boolean = true,
    val currentOdometerKm: Int = 0,
    val obdEnabled: Boolean = true,
    val obdDeviceAddress: String? = null,
    val fuelTankCapacityLiters: Float = 120f,
    val activeObdPids: List<ObdPid> = listOf(
        ObdPid.COOLANT_TEMP,
        ObdPid.INTAKE_TEMP
    ),
    val oilPidRemovedV5: Boolean = true,
    val obdDefaultsV6: Boolean = true,
    val customHeaderText: String = "Sofim Multijet",
    val tileOpacity: Float = 0.72f,
    val tileBlurEnabled: Boolean = true,
    val wallpaperStyle: WallpaperStyle = WallpaperStyle.CUSTOM_GRADIENT,
    val gradientTopHex: Long = 0xFF0A1428L,
    val gradientMidHex: Long = 0xFF754233L,
    val gradientBotHex: Long = 0xFF080A0FL,
    val gradientTopPct: Float = 0.34f,
    val gradientMidPct: Float = 0.68f,
    val gradientBotPct: Float = 0.90f,
    val customWallpaperUri: String? = null,
    val sortMode: TileSortMode = TileSortMode.MANUAL,
    val githubRepoForOta: String = "andrewu1337-hub/DucatoLauncher"
)
