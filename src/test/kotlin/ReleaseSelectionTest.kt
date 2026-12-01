package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.network.GithubAsset
import com.alananasss.kittytune.data.network.GithubRelease
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReleaseSelectionTest {
    private val asset = GithubAsset("KittyTune-x64.msi", "api", "download", "application/octet-stream", 1)
    private fun release(tag: String, draft: Boolean = false, prerelease: Boolean = false, assets: Boolean = true) =
        GithubRelease(tagName = tag, assets = if (assets) listOf(asset) else emptyList(), draft = draft, prerelease = prerelease)

    @Test fun `2_x finds its next release even while the 1_9 bridge holds the latest flag`() {
        val releases = listOf(release("v1.9.0"), release("v2.0.1"), release("v2.0.0"), release("v2.1.0", prerelease = true))
        assertEquals("v2.0.1", UpdateManager.newestRelease(releases, "2.0.0")?.versionName)
    }

    @Test fun `nothing newer, drafts and empty releases are ignored`() {
        val releases = listOf(release("v1.9.0"), release("v3.0.0", draft = true), release("v2.5.0", assets = false))
        assertNull(UpdateManager.newestRelease(releases, "2.0.0"))
    }
}
