package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.domain.model.CaptureMethod
import com.example.domain.model.DriverProfile
import com.example.domain.model.FareBandRule
import com.example.domain.model.PickupLimitMode
import com.example.domain.model.RegexConfig
import com.example.domain.model.RuleConfig
import com.example.domain.model.Verdict
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "acepta_o_nel_prefs")

class SettingsStore(private val context: Context) {

  private object Keys {
    val DRIVER_NAME = stringPreferencesKey("driver_name")
    val MOTO_MODEL = stringPreferencesKey("moto_model")
    val KM_PER_LITER = doublePreferencesKey("km_per_liter")
    val GAS_PRICE = doublePreferencesKey("gas_price")
    val DAILY_NET_GOAL = doublePreferencesKey("daily_net_goal")
    val DAILY_WORK_HOURS = intPreferencesKey("daily_work_hours")
    val CAPTURE_METHOD = stringPreferencesKey("capture_method")
    val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    val ADS_REMOVED = booleanPreferencesKey("ads_removed")
    val OTA_UPDATE_URL = stringPreferencesKey("ota_update_url")
    val LAST_OTA_CHECK_MILLIS = longPreferencesKey("last_ota_check_millis")

    val MIN_HOURLY_ENABLED = booleanPreferencesKey("min_hourly_enabled")
    val MIN_HOURLY_MXN = doublePreferencesKey("min_hourly_mxn")
    val MIN_PER_KM_ENABLED = booleanPreferencesKey("min_per_km_enabled")
    val MIN_PER_KM_MXN = doublePreferencesKey("min_per_km_mxn")
    val MAX_PICKUP_ENABLED = booleanPreferencesKey("max_pickup_enabled")
    val MAX_PICKUP_MODE = stringPreferencesKey("max_pickup_mode")
    val MAX_PICKUP_KM = doublePreferencesKey("max_pickup_km")
    val MAX_PICKUP_MIN = intPreferencesKey("max_pickup_min")
    val MAX_TRIP_TIME_ENABLED = booleanPreferencesKey("max_trip_time_enabled")
    val MAX_TRIP_MIN = intPreferencesKey("max_trip_min")
    val MIN_FARE_ENABLED = booleanPreferencesKey("min_fare_enabled")
    val MIN_FARE_MXN = doublePreferencesKey("min_fare_mxn")
    val MIN_PROFIT_ENABLED = booleanPreferencesKey("min_profit_enabled")
    val MIN_PROFIT_MXN = doublePreferencesKey("min_profit_mxn")
    val HAS_MIN_PROFIT = booleanPreferencesKey("has_min_profit")
    val MAX_TRIP_DIST_ENABLED = booleanPreferencesKey("max_trip_dist_enabled")
    val MAX_TRIP_DIST_KM = doublePreferencesKey("max_trip_dist_km")
    val HAS_MAX_TRIP_DIST = booleanPreferencesKey("has_max_trip_dist")

    val AVOID_ZONE_ENABLED = booleanPreferencesKey("avoid_zone_enabled")
    val AVOID_ZONE_NAME = stringPreferencesKey("avoid_zone_name")
    val AVOID_ZONES_JSON = stringPreferencesKey("avoid_zones_json")
    val AVOID_ZONE_MIN_KM = doublePreferencesKey("avoid_zone_min_km")
    val HAS_AVOID_ZONE_MIN_KM = booleanPreferencesKey("has_avoid_zone_min_km")

    val FARE_BANDS_ENABLED = booleanPreferencesKey("fare_bands_enabled")
    val FARE_BANDS_JSON = stringPreferencesKey("fare_bands_json")

    val STREAK_ENABLED = booleanPreferencesKey("streak_enabled")
    val STREAK_MAX_REJECTIONS = intPreferencesKey("streak_max_rejections")
    val STREAK_OVERRIDE_FARE = doublePreferencesKey("streak_override_fare")

    val REGEX_FARE = stringPreferencesKey("regex_fare")
    val REGEX_KM = stringPreferencesKey("regex_km")
    val REGEX_PICKUP_MIN = stringPreferencesKey("regex_pickup_min")
    val REGEX_PICKUP_KM = stringPreferencesKey("regex_pickup_km")
    val REGEX_TRIP_MIN = stringPreferencesKey("regex_trip_min")
    val REGEX_DEST = stringPreferencesKey("regex_dest")
  }

  val driverProfileFlow: Flow<DriverProfile> = context.dataStore.data.map { prefs ->
    val storedMethod = prefs[Keys.CAPTURE_METHOD]?.let {
      runCatching { CaptureMethod.valueOf(it) }.getOrNull()
    } ?: CaptureMethod.AUTOMATIC
    val safeMethod = if (!BuildConfig.ALLOW_ACCESSIBILITY_FALLBACK &&
      storedMethod == CaptureMethod.ACCESSIBILITY_FALLBACK
    ) {
      CaptureMethod.AUTOMATIC
    } else {
      storedMethod
    }

    DriverProfile(
      driverName = prefs[Keys.DRIVER_NAME] ?: "",
      motorcycleMakeModel = prefs[Keys.MOTO_MODEL] ?: "",
      kmPerLiter = prefs[Keys.KM_PER_LITER] ?: 35.0,
      gasPricePerLiterMxn = prefs[Keys.GAS_PRICE] ?: 24.5,
      dailyNetGoalMxn = prefs[Keys.DAILY_NET_GOAL] ?: 700.0,
      dailyWorkHours = prefs[Keys.DAILY_WORK_HOURS] ?: 8,
      captureMethod = safeMethod,
      onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
      adsRemoved = prefs[Keys.ADS_REMOVED] ?: false,
      otaUpdateUrl = prefs[Keys.OTA_UPDATE_URL] ?: com.example.ota.OtaChannelDefaults.DEFAULT_OTA_URL,
      lastOtaCheckMillis = prefs[Keys.LAST_OTA_CHECK_MILLIS] ?: 0L
    )
  }

  val ruleConfigFlow: Flow<RuleConfig> = context.dataStore.data.map { prefs ->
    val kmPerLiter = prefs[Keys.KM_PER_LITER] ?: 35.0
    val gasPrice = prefs[Keys.GAS_PRICE] ?: 24.5
    val costPerKm = if (kmPerLiter > 0.0) gasPrice / kmPerLiter else 0.0
    val dailyGoal = prefs[Keys.DAILY_NET_GOAL] ?: 700.0
    val workHours = (prefs[Keys.DAILY_WORK_HOURS] ?: 8).coerceAtLeast(1)
    val defaultHourly = (dailyGoal / workHours).roundToInt().toDouble()

    val legacyZone = prefs[Keys.AVOID_ZONE_NAME]?.trim().orEmpty()
    val avoidZones = decodeAvoidZones(prefs[Keys.AVOID_ZONES_JSON], legacyZone)

    RuleConfig(
      minHourlyEnabled = prefs[Keys.MIN_HOURLY_ENABLED] ?: true,
      minHourlyMxn = prefs[Keys.MIN_HOURLY_MXN] ?: defaultHourly,
      minPerKmEnabled = prefs[Keys.MIN_PER_KM_ENABLED] ?: true,
      minPerKmMxn = prefs[Keys.MIN_PER_KM_MXN] ?: 6.0,
      maxPickupEnabled = prefs[Keys.MAX_PICKUP_ENABLED] ?: false,
      maxPickupMode = prefs[Keys.MAX_PICKUP_MODE]?.let {
        runCatching { PickupLimitMode.valueOf(it) }.getOrNull()
      } ?: PickupLimitMode.KM,
      maxPickupKm = prefs[Keys.MAX_PICKUP_KM] ?: 3.0,
      maxPickupMinutes = prefs[Keys.MAX_PICKUP_MIN] ?: 7,
      maxTripTimeEnabled = prefs[Keys.MAX_TRIP_TIME_ENABLED] ?: false,
      maxTripMinutes = prefs[Keys.MAX_TRIP_MIN] ?: 20,
      minFareEnabled = prefs[Keys.MIN_FARE_ENABLED] ?: true,
      minFareMxn = prefs[Keys.MIN_FARE_MXN] ?: 18.0,
      minProfitEnabled = prefs[Keys.MIN_PROFIT_ENABLED] ?: false,
      minProfitMxn = if (prefs[Keys.HAS_MIN_PROFIT] == true) prefs[Keys.MIN_PROFIT_MXN] else null,
      maxTripDistanceEnabled = prefs[Keys.MAX_TRIP_DIST_ENABLED] ?: false,
      maxTripDistanceKm = if (prefs[Keys.HAS_MAX_TRIP_DIST] == true) prefs[Keys.MAX_TRIP_DIST_KM] else null,
      avoidZoneEnabled = prefs[Keys.AVOID_ZONE_ENABLED] ?: false,
      avoidZones = avoidZones,
      avoidZoneMinKm = if (prefs[Keys.HAS_AVOID_ZONE_MIN_KM] == false) null else (prefs[Keys.AVOID_ZONE_MIN_KM] ?: 15.0),
      fareBandsEnabled = prefs[Keys.FARE_BANDS_ENABLED] ?: false,
      fareBands = decodeFareBands(prefs[Keys.FARE_BANDS_JSON]),
      rejectionStreakEnabled = prefs[Keys.STREAK_ENABLED] ?: false,
      maxConsecutiveRejections = prefs[Keys.STREAK_MAX_REJECTIONS] ?: 2,
      streakOverrideMinFareMxn = prefs[Keys.STREAK_OVERRIDE_FARE] ?: 35.0,
      costPerKmMxn = costPerKm
    )
  }

  val regexConfigFlow: Flow<RegexConfig> = context.dataStore.data.map { prefs ->
    val defaults = RegexConfig()
    RegexConfig(
      farePattern = prefs[Keys.REGEX_FARE] ?: defaults.farePattern,
      tripKmPattern = prefs[Keys.REGEX_KM] ?: defaults.tripKmPattern,
      pickupMinutesPattern = prefs[Keys.REGEX_PICKUP_MIN] ?: defaults.pickupMinutesPattern,
      pickupKmPattern = prefs[Keys.REGEX_PICKUP_KM] ?: defaults.pickupKmPattern,
      tripMinutesPattern = prefs[Keys.REGEX_TRIP_MIN] ?: defaults.tripMinutesPattern,
      destinationPattern = prefs[Keys.REGEX_DEST] ?: defaults.destinationPattern
    )
  }

  suspend fun saveProfile(profile: DriverProfile) {
    context.dataStore.edit { prefs ->
      prefs[Keys.DRIVER_NAME] = profile.driverName.trim()
      prefs[Keys.MOTO_MODEL] = profile.motorcycleMakeModel.trim()
      prefs[Keys.KM_PER_LITER] = profile.kmPerLiter
      prefs[Keys.GAS_PRICE] = profile.gasPricePerLiterMxn
      prefs[Keys.DAILY_NET_GOAL] = profile.dailyNetGoalMxn
      prefs[Keys.DAILY_WORK_HOURS] = profile.dailyWorkHours
      prefs[Keys.CAPTURE_METHOD] = profile.captureMethod.name
      prefs[Keys.ONBOARDING_DONE] = profile.onboardingCompleted
      prefs[Keys.ADS_REMOVED] = profile.adsRemoved
      prefs[Keys.OTA_UPDATE_URL] = profile.otaUpdateUrl.trim()
        .ifEmpty { com.example.ota.OtaChannelDefaults.DEFAULT_OTA_URL }
      prefs[Keys.LAST_OTA_CHECK_MILLIS] = profile.lastOtaCheckMillis
    }
  }

  suspend fun saveRuleConfig(rules: RuleConfig) {
    context.dataStore.edit { prefs ->
      prefs[Keys.MIN_HOURLY_ENABLED] = rules.minHourlyEnabled
      prefs[Keys.MIN_HOURLY_MXN] = rules.minHourlyMxn
      prefs[Keys.MIN_PER_KM_ENABLED] = rules.minPerKmEnabled
      prefs[Keys.MIN_PER_KM_MXN] = rules.minPerKmMxn
      prefs[Keys.MAX_PICKUP_ENABLED] = rules.maxPickupEnabled
      prefs[Keys.MAX_PICKUP_MODE] = rules.maxPickupMode.name
      prefs[Keys.MAX_PICKUP_KM] = rules.maxPickupKm
      prefs[Keys.MAX_PICKUP_MIN] = rules.maxPickupMinutes
      prefs[Keys.MAX_TRIP_TIME_ENABLED] = rules.maxTripTimeEnabled
      prefs[Keys.MAX_TRIP_MIN] = rules.maxTripMinutes
      prefs[Keys.MIN_FARE_ENABLED] = rules.minFareEnabled
      prefs[Keys.MIN_FARE_MXN] = rules.minFareMxn
      prefs[Keys.MIN_PROFIT_ENABLED] = rules.minProfitEnabled
      if (rules.minProfitMxn != null) {
        prefs[Keys.HAS_MIN_PROFIT] = true
        prefs[Keys.MIN_PROFIT_MXN] = rules.minProfitMxn
      } else {
        prefs[Keys.HAS_MIN_PROFIT] = false
      }
      prefs[Keys.MAX_TRIP_DIST_ENABLED] = rules.maxTripDistanceEnabled
      if (rules.maxTripDistanceKm != null) {
        prefs[Keys.HAS_MAX_TRIP_DIST] = true
        prefs[Keys.MAX_TRIP_DIST_KM] = rules.maxTripDistanceKm
      } else {
        prefs[Keys.HAS_MAX_TRIP_DIST] = false
      }
      prefs[Keys.AVOID_ZONE_ENABLED] = rules.avoidZoneEnabled
      prefs[Keys.AVOID_ZONES_JSON] = encodeStringList(rules.avoidZones)
      prefs.remove(Keys.AVOID_ZONE_NAME)
      if (rules.avoidZoneMinKm != null) {
        prefs[Keys.HAS_AVOID_ZONE_MIN_KM] = true
        prefs[Keys.AVOID_ZONE_MIN_KM] = rules.avoidZoneMinKm
      } else {
        prefs[Keys.HAS_AVOID_ZONE_MIN_KM] = false
      }
      prefs[Keys.FARE_BANDS_ENABLED] = rules.fareBandsEnabled
      prefs[Keys.FARE_BANDS_JSON] = encodeFareBands(rules.fareBands)
      prefs[Keys.STREAK_ENABLED] = rules.rejectionStreakEnabled
      prefs[Keys.STREAK_MAX_REJECTIONS] = rules.maxConsecutiveRejections
      prefs[Keys.STREAK_OVERRIDE_FARE] = rules.streakOverrideMinFareMxn
    }
  }

  suspend fun saveRegexConfig(config: RegexConfig) {
    context.dataStore.edit { prefs ->
      prefs[Keys.REGEX_FARE] = config.farePattern
      prefs[Keys.REGEX_KM] = config.tripKmPattern
      prefs[Keys.REGEX_PICKUP_MIN] = config.pickupMinutesPattern
      prefs[Keys.REGEX_PICKUP_KM] = config.pickupKmPattern
      prefs[Keys.REGEX_TRIP_MIN] = config.tripMinutesPattern
      prefs[Keys.REGEX_DEST] = config.destinationPattern
    }
  }

  suspend fun setAdsRemoved(removed: Boolean) {
    context.dataStore.edit { prefs ->
      prefs[Keys.ADS_REMOVED] = removed
    }
  }

  suspend fun updateLastOtaCheckMillis(timestampMillis: Long) {
    context.dataStore.edit { prefs ->
      prefs[Keys.LAST_OTA_CHECK_MILLIS] = timestampMillis
    }
  }

  private fun encodeFareBands(bands: List<FareBandRule>): String {
    val array = JSONArray()
    bands.forEach { band ->
      val obj = JSONObject().apply {
        put("id", band.id)
        put("name", band.name)
        put("enabled", band.enabled)
        put("minFareMxn", band.minFareMxn)
        put("maxFareMxn", band.maxFareMxn)
        if (band.minKm != null) put("minKm", band.minKm)
        if (band.maxKm != null) put("maxKm", band.maxKm)
        if (band.maxPickupMinutes != null) put("maxPickupMinutes", band.maxPickupMinutes)
        put("targetVerdict", band.targetVerdict.name)
      }
      array.put(obj)
    }
    return array.toString()
  }

  private fun decodeFareBands(raw: String?): List<FareBandRule> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val array = JSONArray(raw)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.getJSONObject(i)
          add(
            FareBandRule(
              id = obj.getString("id"),
              name = obj.getString("name"),
              enabled = obj.optBoolean("enabled", true),
              minFareMxn = obj.getDouble("minFareMxn"),
              maxFareMxn = obj.getDouble("maxFareMxn"),
              minKm = if (obj.has("minKm")) obj.getDouble("minKm") else null,
              maxKm = if (obj.has("maxKm")) obj.getDouble("maxKm") else null,
              maxPickupMinutes = if (obj.has("maxPickupMinutes")) obj.getInt("maxPickupMinutes") else null,
              targetVerdict = runCatching {
                Verdict.valueOf(obj.optString("targetVerdict", Verdict.ACEPTA.name))
              }.getOrDefault(Verdict.ACEPTA)
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun encodeStringList(values: List<String>): String {
    val array = JSONArray()
    values.distinct().forEach { array.put(it) }
    return array.toString()
  }

  private fun decodeAvoidZones(rawJson: String?, legacySingle: String): List<String> {
    if (!rawJson.isNullOrBlank()) {
      return runCatching {
        val array = JSONArray(rawJson)
        buildList {
          for (i in 0 until array.length()) {
            val item = array.optString(i).trim()
            if (item.isNotEmpty()) add(item)
          }
        }
      }.getOrDefault(emptyList())
    }
    return if (legacySingle.isNotBlank()) listOf(legacySingle) else emptyList()
  }
}
