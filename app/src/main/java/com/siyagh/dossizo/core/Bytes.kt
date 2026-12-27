package com.siyagh.dossizo.core

/** 1 KB vaut 1 000 octets : le fichier passe aussi sur les sites qui comptent 1 024 octets. */
const val BYTES_PER_KB = 1_000L

const val MIN_CUSTOM_KB = 10
const val MAX_CUSTOM_KB = 10_000

fun kbToBytes(kb: Int): Long = kb * BYTES_PER_KB

/** Arrondi au KB supérieur, pour ne jamais afficher un poids plus petit que le poids réel. */
fun bytesToKbCeil(bytes: Long): Int = ((bytes + BYTES_PER_KB - 1) / BYTES_PER_KB).toInt()

/** Renvoie la valeur saisie, ou null si elle est vide, invalide ou hors bornes. */
fun parseCustomKb(text: String): Int? = parseBounded(text, MIN_CUSTOM_KB, MAX_CUSTOM_KB)

fun parseBounded(text: String, min: Int, max: Int): Int? =
    text.trim().toIntOrNull()?.takeIf { it in min..max }

/** Gain en pourcentage, arrondi vers le bas : le gain annoncé est toujours atteint. */
fun savedPercent(before: Long, after: Long): Int =
    if (before <= 0 || after >= before) 0 else ((before - after) * 100 / before).toInt()
