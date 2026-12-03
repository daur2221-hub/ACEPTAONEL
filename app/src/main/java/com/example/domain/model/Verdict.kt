package com.example.domain.model

enum class Verdict(val severity: Int, val labelEs: String) {
  PENDIENTE(severity = 0, labelEs = "PENDIENTE"),
  SIN_REGLA(severity = 0, labelEs = "SIN REGLA"),
  ACEPTA(severity = 1, labelEs = "ACEPTA"),
  MAS_O_MENOS(severity = 2, labelEs = "MÁS O MENOS"),
  NEL(severity = 3, labelEs = "NEL");

  companion object {
    fun worstOf(verdicts: Collection<Verdict>): Verdict {
      if (verdicts.isEmpty()) return SIN_REGLA
      return verdicts.maxBy { it.severity }
    }
  }
}
