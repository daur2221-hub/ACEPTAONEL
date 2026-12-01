package com.example.domain.model

import java.text.Normalizer

data class ParsedDestinationZone(
  val canonicalName: String,
  val isCdmxAlcaldia: Boolean,
  val isGenericCdmx: Boolean = false
)

object ZoneCatalog {
  const val ALL_CDMX = "Toda la Ciudad de México"

  val CDMX_ALCALDIAS: List<String> = listOf(
    "Álvaro Obregón",
    "Azcapotzalco",
    "Benito Juárez",
    "Coyoacán",
    "Cuajimalpa",
    "Cuauhtémoc",
    "Gustavo A. Madero",
    "Iztacalco",
    "Iztapalapa",
    "Magdalena Contreras",
    "Miguel Hidalgo",
    "Milpa Alta",
    "Tláhuac",
    "Tlalpan",
    "Venustiano Carranza",
    "Xochimilco"
  )

  val EDOMEX_MUNICIPALITIES: List<String> = listOf(
    "Ecatepec",
    "Nezahualcóyotl",
    "Naucalpan",
    "Tlalnepantla",
    "Atizapán",
    "Huixquilucan",
    "Tultitlán",
    "Coacalco",
    "Tecámac",
    "Chimalhuacán",
    "Valle de Chalco",
    "Ixtapaluca",
    "La Paz",
    "Chicoloapan",
    "Texcoco",
    "Toluca"
  )

  val ALL_ZONES: List<String> = listOf(ALL_CDMX) + CDMX_ALCALDIAS + EDOMEX_MUNICIPALITIES
}

object ZoneMatcher {

  private data class ZoneAliasEntry(
    val normalizedAlias: String,
    val canonicalName: String,
    val isCdmxAlcaldia: Boolean
  )

  private val aliasEntries: List<ZoneAliasEntry> = listOf(
    // CDMX 16 alcaldías + aliases
    ZoneAliasEntry("alvaro obregon", "Álvaro Obregón", true),
    ZoneAliasEntry("del alvaro obregon", "Álvaro Obregón", true),
    ZoneAliasEntry("alc alvaro obregon", "Álvaro Obregón", true),
    ZoneAliasEntry("alcaldia alvaro obregon", "Álvaro Obregón", true),
    ZoneAliasEntry("azcapotzalco", "Azcapotzalco", true),
    ZoneAliasEntry("benito juarez", "Benito Juárez", true),
    ZoneAliasEntry("coyoacan", "Coyoacán", true),
    ZoneAliasEntry("cuajimalpa de morelos", "Cuajimalpa", true),
    ZoneAliasEntry("cuajimalpa", "Cuajimalpa", true),
    ZoneAliasEntry("cuauhtemoc", "Cuauhtémoc", true),
    ZoneAliasEntry("gustavo a madero", "Gustavo A. Madero", true),
    ZoneAliasEntry("gustavo a. madero", "Gustavo A. Madero", true),
    ZoneAliasEntry("gustavo adolfo madero", "Gustavo A. Madero", true),
    ZoneAliasEntry("gam", "Gustavo A. Madero", true),
    ZoneAliasEntry("g a m", "Gustavo A. Madero", true),
    ZoneAliasEntry("iztacalco", "Iztacalco", true),
    ZoneAliasEntry("iztapalapa", "Iztapalapa", true),
    ZoneAliasEntry("la magdalena contreras", "Magdalena Contreras", true),
    ZoneAliasEntry("magdalena contreras", "Magdalena Contreras", true),
    ZoneAliasEntry("miguel hidalgo", "Miguel Hidalgo", true),
    ZoneAliasEntry("milpa alta", "Milpa Alta", true),
    ZoneAliasEntry("tlahuac", "Tláhuac", true),
    ZoneAliasEntry("tlalpan", "Tlalpan", true),
    ZoneAliasEntry("venustiano carranza", "Venustiano Carranza", true),
    ZoneAliasEntry("v carranza", "Venustiano Carranza", true),
    ZoneAliasEntry("xochimilco", "Xochimilco", true),

    // Estado de México municipalities + aliases
    ZoneAliasEntry("ecatepec de morelos", "Ecatepec", false),
    ZoneAliasEntry("ecatepec", "Ecatepec", false),
    ZoneAliasEntry("ciudad nezahualcoyotl", "Nezahualcóyotl", false),
    ZoneAliasEntry("cd nezahualcoyotl", "Nezahualcóyotl", false),
    ZoneAliasEntry("nezahualcoyotl", "Nezahualcóyotl", false),
    ZoneAliasEntry("neza", "Nezahualcóyotl", false),
    ZoneAliasEntry("naucalpan de juarez", "Naucalpan", false),
    ZoneAliasEntry("naucalpan", "Naucalpan", false),
    ZoneAliasEntry("tlalnepantla de baz", "Tlalnepantla", false),
    ZoneAliasEntry("tlalnepantla", "Tlalnepantla", false),
    ZoneAliasEntry("atizapan de zaragoza", "Atizapán", false),
    ZoneAliasEntry("ciudad lopez mateos", "Atizapán", false),
    ZoneAliasEntry("atizapan", "Atizapán", false),
    ZoneAliasEntry("huixquilucan de degollado", "Huixquilucan", false),
    ZoneAliasEntry("huixquilucan", "Huixquilucan", false),
    ZoneAliasEntry("tultitlan de mariano escobedo", "Tultitlán", false),
    ZoneAliasEntry("tultitlan", "Tultitlán", false),
    ZoneAliasEntry("coacalco de berriozabal", "Coacalco", false),
    ZoneAliasEntry("coacalco", "Coacalco", false),
    ZoneAliasEntry("tecamac de felipe villanueva", "Tecámac", false),
    ZoneAliasEntry("tecamac", "Tecámac", false),
    ZoneAliasEntry("chimalhuacan", "Chimalhuacán", false),
    ZoneAliasEntry("valle de chalco solidaridad", "Valle de Chalco", false),
    ZoneAliasEntry("valle de chalco", "Valle de Chalco", false),
    ZoneAliasEntry("ixtapaluca", "Ixtapaluca", false),
    ZoneAliasEntry("los reyes la paz", "La Paz", false),
    ZoneAliasEntry("los reyes acaq", "La Paz", false),
    ZoneAliasEntry("la paz", "La Paz", false),
    ZoneAliasEntry("san vicente chicoloapan", "Chicoloapan", false),
    ZoneAliasEntry("chicoloapan", "Chicoloapan", false),
    ZoneAliasEntry("texcoco de mora", "Texcoco", false),
    ZoneAliasEntry("texcoco", "Texcoco", false),
    ZoneAliasEntry("toluca de lerdo", "Toluca", false),
    ZoneAliasEntry("toluca", "Toluca", false)
  ).sortedByDescending { it.normalizedAlias.length }

  private val cdmxGenericAliases = setOf(
    "cdmx",
    "ciudad de mexico",
    "cd de mexico",
    "distrito federal",
    "d f"
  )

  private val streetPrefixes = Regex(
    """^(?:calle|c\.?|av\.?|avenida|blvd\.?|boulevard|calz\.?|calzada|cerrada|cda\.?|priv\.?|privada|andador|prol\.?|prolongacion|paseo|circuito|cto\.?|eje|viaducto|periferico|carretera|camino|retorno|glorieta|diag\.?|diagonal)\b"""
  )

  private val coloniaPrefixes = Regex(
    """^(?:col\.?|colonia|fracc\.?|fraccionamiento|barrio|bo\.?|unidad|u\.?\s*h\.?|ampl\.?|ampliacion|ejido|pueblo|secc\.?|seccion|mz\.?|manzana)\b"""
  )

  private val alcaldiaStripPrefix = Regex(
    """^(?:alcaldia|alc\.?|delegacion|del\.?|municipio|mpio\.?)\s+"""
  )

  fun normalize(value: String): String {
    val decomposed = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
    return decomposed
      .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
      .replace(Regex("[.,;:/()\\[\\]]+"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
  }

  /**
   * Extracts the destination's alcaldía or municipio with high confidence from an address string.
   * Avoids false matches on street names (e.g. "Calle Álvaro Obregón 85, Roma Norte")
   * or colonia names (e.g. "Col. Benito Juárez, Nezahualcóyotl").
   */
  fun extractCanonicalZone(destinationAddress: String?): ParsedDestinationZone? {
    if (destinationAddress.isNullOrBlank()) return null

    val rawSegments = destinationAddress
      .split(',', ';', '\n')
      .map { it.trim() }
      .filter { it.isNotEmpty() }

    if (rawSegments.isEmpty()) return null

    var foundGenericCdmx = false

    // Scan right-to-left: state/CDMX is usually last, alcaldía/municipio immediately precedes it
    for (index in rawSegments.indices.reversed()) {
      val segment = rawSegments[index]
      val normRaw = normalize(segment)
      if (normRaw.isEmpty()) continue

      // When multiple comma segments exist, index 0 is almost always the street address
      val looksLikeStreet = streetPrefixes.containsMatchIn(normRaw) ||
        (rawSegments.size > 1 && index == 0) ||
        (rawSegments.size == 1 && Regex("""\b\d{1,4}\b""").containsMatchIn(normRaw) &&
          !Regex("""^\d{5}\b""").containsMatchIn(normRaw))
      if (looksLikeStreet) continue

      // Strip leading 5-digit postal code and optional "Alcaldía "/"Municipio " prefix
      val withoutZip = normRaw
        .replace(Regex("""^\d{5}\s*"""), "")
        .replace(alcaldiaStripPrefix, "")
        .trim()
      if (withoutZip.isEmpty()) continue

      // Do not match a colonia segment ("Col. Benito Juárez") against an alcaldía
      if (coloniaPrefixes.containsMatchIn(withoutZip)) continue

      // Check exact alias match on this segment (ignoring trailing "cdmx" or "mex" state tags)
      val cleanedTokens = withoutZip
        .replace(Regex("""\b(?:cdmx|ciudad de mexico|estado de mexico|edomex|mex|mexico)\b"""), "")
        .trim()

      val specificMatch = aliasEntries.firstOrNull { entry ->
        cleanedTokens == entry.normalizedAlias || withoutZip == entry.normalizedAlias
      }
      if (specificMatch != null) {
        return ParsedDestinationZone(
          canonicalName = specificMatch.canonicalName,
          isCdmxAlcaldia = specificMatch.isCdmxAlcaldia,
          isGenericCdmx = false
        )
      }

      if (cdmxGenericAliases.any { withoutZip == it || normRaw.endsWith(" $it") }) {
        foundGenericCdmx = true
      }
    }

    return if (foundGenericCdmx) {
      ParsedDestinationZone(
        canonicalName = "Ciudad de México",
        isCdmxAlcaldia = true,
        isGenericCdmx = true
      )
    } else {
      null
    }
  }

  /**
   * Matches the parsed destination alcaldía/municipio against the driver's selected avoid zones.
   * Returns the matched zone label if avoided, or null if no confident match.
   */
  fun findAvoidedZoneMatch(
    destinationAddress: String?,
    selectedAvoidZones: List<String>
  ): String? {
    if (selectedAvoidZones.isEmpty()) return null
    val parsed = extractCanonicalZone(destinationAddress) ?: return null

    val normalizedSelections = selectedAvoidZones.map { normalize(it) }.toSet()
    val allCdmxSelected = normalizedSelections.contains(normalize(ZoneCatalog.ALL_CDMX))

    if (allCdmxSelected && parsed.isCdmxAlcaldia) {
      return if (parsed.isGenericCdmx) ZoneCatalog.ALL_CDMX else parsed.canonicalName
    }

    if (parsed.isGenericCdmx) {
      // Only CDMX was detected without a specific alcaldía; don't guess a single alcaldía
      return null
    }

    val parsedNorm = normalize(parsed.canonicalName)
    return if (normalizedSelections.contains(parsedNorm)) {
      parsed.canonicalName
    } else {
      null
    }
  }
}
