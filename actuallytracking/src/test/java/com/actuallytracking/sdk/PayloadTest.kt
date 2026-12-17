package com.actuallytracking.sdk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PayloadTest {
    @Test
    fun trackPayloadMatchesTheTrackApi() {
        val json = TrackPayload(
            name = "signup_completed",
            properties = mapOf("plan" to "pro", "__path" to "/onboarding"),
            profileId = "user-42"
        ).toJson()

        assertEquals("track", json.getString("type"))
        val payload = json.getJSONObject("payload")
        assertEquals("signup_completed", payload.getString("name"))
        assertEquals("user-42", payload.getString("profileId"))
        assertEquals("pro", payload.getJSONObject("properties").getString("plan"))
        assertEquals("/onboarding", payload.getJSONObject("properties").getString("__path"))
    }

    @Test
    fun identifyPayloadKeepsTraitsOutOfProperties() {
        val json = IdentifyPayload(
            profileId = "user-42",
            email = "a@example.com",
            properties = mapOf("plan" to "pro")
        ).toJson()

        assertEquals("identify", json.getString("type"))
        val payload = json.getJSONObject("payload")
        assertEquals("a@example.com", payload.getString("email"))
        assertEquals("pro", payload.getJSONObject("properties").getString("plan"))
        assertFalse(payload.has("firstName"))
    }

    @Test
    fun counterPayloadsOmitAMissingValue() {
        val json = IncrementPayload(profileId = "user-42", property = "logins").toJson()

        assertEquals("increment", json.getString("type"))
        assertFalse(json.getJSONObject("payload").has("value"))
    }
}
