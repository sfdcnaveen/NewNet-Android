package com.newnet.android.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class RdapResult(
    val query: String,
    val isIp: Boolean,
    val handle: String? = null,
    val name: String? = null,
    val registrarOrOrg: String? = null,
    val country: String? = null,
    val status: List<String> = emptyList(),
    val createdDate: String? = null,
    val expiryDate: String? = null,
    val updatedDate: String? = null,
    val nameservers: List<String> = emptyList(),
    val range: String? = null,
)

/**
 * Pure Kotlin parser for RDAP JSON responses over HTTPS (zero cleartext port-43 WHOIS needed).
 */
object RdapModels {
    private val json = Json { ignoreUnknownKeys = true }

    fun buildRdapUrl(rawQuery: String): Pair<String, String>? {
        val cleaned = rawQuery.trim().lowercase()
            .removePrefix("https://").removePrefix("http://")
            .substringBefore('/').substringBefore('?').substringBefore('#')
            .trimEnd('.')
        val normalized = PingModels.normalizeHost(cleaned) ?: return null
        val isIp = SubnetCalculator.parseIpv4(normalized) != null || PingModels.isIpv6Literal(normalized)
        val url = if (isIp) {
            "https://rdap.org/ip/$normalized"
        } else {
            "https://rdap.org/domain/$normalized"
        }
        return normalized to url
    }

    fun parse(rawJson: String, query: String, isIp: Boolean): RdapResult? = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val handle = root["handle"]?.jsonPrimitive?.contentOrNull
        val name = root["ldhName"]?.jsonPrimitive?.contentOrNull
            ?: root["name"]?.jsonPrimitive?.contentOrNull
        val country = root["country"]?.jsonPrimitive?.contentOrNull
        val status = root["status"]?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            .orEmpty()
        val nameservers = root["nameservers"]?.jsonArray
            ?.mapNotNull { it.jsonObject["ldhName"]?.jsonPrimitive?.contentOrNull }
            .orEmpty()

        var created: String? = null
        var expires: String? = null
        var updated: String? = null
        root["events"]?.jsonArray?.forEach { elem ->
            val obj = elem.jsonObject
            val action = obj["eventAction"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            val date = obj["eventDate"]?.jsonPrimitive?.contentOrNull?.take(10)
            when {
                "registration" in action && created == null -> created = date
                "expiration" in action && expires == null -> expires = date
                "last changed" in action && updated == null -> updated = date
            }
        }

        val org = extractOrgOrRegistrar(root["entities"] as? JsonArray)
        val range = if (isIp) {
            val start = root["startAddress"]?.jsonPrimitive?.contentOrNull
            val end = root["endAddress"]?.jsonPrimitive?.contentOrNull
            if (start != null && end != null) "$start – $end" else null
        } else {
            null
        }

        RdapResult(
            query = query,
            isIp = isIp,
            handle = handle,
            name = name,
            registrarOrOrg = org,
            country = country,
            status = status,
            createdDate = created,
            expiryDate = expires,
            updatedDate = updated,
            nameservers = nameservers,
            range = range,
        )
    }.getOrNull()

    private fun extractOrgOrRegistrar(entities: JsonArray?): String? {
        if (entities == null) return null
        val preferredRoles = listOf("registrar", "registrant", "administrative", "technical")
        val ranked = entities.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val roles = obj["roles"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase() }.orEmpty()
            val vcardFn = extractVcardFn(obj["vcardArray"] as? JsonArray) ?: return@mapNotNull null
            val score = preferredRoles.indexOfFirst { it in roles }.let { if (it < 0) 99 else it }
            score to vcardFn
        }.sortedBy { it.first }
        return ranked.firstOrNull()?.second
    }

    private fun extractVcardFn(vcardArray: JsonArray?): String? {
        if (vcardArray == null || vcardArray.size < 2) return null
        val entries = vcardArray[1] as? JsonArray ?: return null
        for (entry in entries) {
            val arr = entry as? JsonArray ?: continue
            if (arr.size >= 4 && arr[0].jsonPrimitive.contentOrNull?.lowercase() == "fn") {
                return arr[3].jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }
            }
        }
        return null
    }
}
