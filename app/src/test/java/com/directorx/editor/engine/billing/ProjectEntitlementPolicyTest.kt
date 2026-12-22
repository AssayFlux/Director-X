package com.directorx.editor.engine.billing

import android.net.Uri
import com.directorx.editor.model.Clip
import com.directorx.editor.model.Effect
import com.directorx.editor.model.EffectType
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectEntitlementPolicyTest {

    private fun clip(
        effects: List<Effect> = emptyList(),
        compoundClips: List<Clip> = emptyList(),
    ) = Clip(
        sourceUri = Uri.parse("file:///project-entitlement-test.mp4"),
        sourceDurationMs = 1_000L,
        timelineStartMs = 0L,
        effects = effects,
        compoundClips = compoundClips,
        isCompound = compoundClips.isNotEmpty(),
    )

    private fun tracks(clip: Clip) = listOf(
        Track(type = TrackType.VIDEO, index = 0, clips = listOf(clip)),
    )

    @Test
    fun standardBackgroundRemovalIsAvailableForEveryTier() {
        val project = tracks(clip(effects = listOf(Effect(type = EffectType.BG_REMOVAL))))

        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.FREE))
        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.PLUS))
        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.PRO))
    }

    @Test
    fun modnetPortraitMattingRequiresProEvenWhenImportedIntoFreeProject() {
        val modnetEffect = Effect(
            type = EffectType.BG_REMOVAL,
            params = mapOf("threshold" to 0.5f, "matting_model" to 1f),
        )
        val project = tracks(clip(effects = listOf(modnetEffect)))

        assertEquals(
            EntitlementFeature.PRO_AI,
            ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.FREE),
        )
        assertEquals(
            EntitlementFeature.PRO_AI,
            ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.PLUS),
        )
        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.PRO))
        assertEquals(
            EntitlementFeature.PRO_AI,
            ProjectEntitlementPolicy.requiredFeatureForEffect(EffectType.BG_REMOVAL, modnetEffect.params),
        )
    }

    @Test
    fun disabledAndUnrelatedEffectsDoNotBlockExport() {
        val project = tracks(
            clip(
                effects = listOf(
                    Effect(type = EffectType.BG_REMOVAL, enabled = false),
                    Effect(type = EffectType.GAUSSIAN_BLUR),
                ),
            ),
        )

        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.FREE))
    }

    @Test
    fun nestedCompoundClipsAreAlsoChecked() {
        val nestedProject = tracks(
            clip(
                compoundClips = listOf(
                    clip(
                        compoundClips = listOf(
                            clip(effects = listOf(Effect(type = EffectType.BG_REMOVAL))),
                        ),
                    ),
                ),
            ),
        )

        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(nestedProject, SubscriptionTier.PLUS))
    }

    @Test
    fun standardBackgroundRemovalDoesNotRequirePaidEntitlement() {
        assertNull(ProjectEntitlementPolicy.requiredFeatureForEffect(EffectType.BG_REMOVAL))
        assertNull(ProjectEntitlementPolicy.requiredFeatureForEffect(EffectType.GAUSSIAN_BLUR))
    }

    @Test
    fun importedColorGradesRequirePlusForExport() {
        val project = tracks(clip().copy(colorGrade = com.directorx.editor.model.ColorGrade()))
        assertEquals(
            EntitlementFeature.PREMIUM_EFFECTS,
            ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.FREE),
        )
        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.PLUS))
        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.PRO))
    }

    @Test
    fun importedKeyframesAndSpeedCurvesRequirePlusForExport() {
        val keyed = tracks(clip().copy(
            keyframes = listOf(com.directorx.editor.model.Keyframe(
                timeOffsetMs = 100L,
                property = com.directorx.editor.model.KeyframeProperty.POSITION_X,
                value = 0.5f,
            )),
        ))
        assertEquals(
            EntitlementFeature.ADVANCED_KEYFRAMES,
            ProjectEntitlementPolicy.firstUnavailableFeature(keyed, SubscriptionTier.FREE),
        )
        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(keyed, SubscriptionTier.PLUS))

        val curved = tracks(clip().copy(
            speedCurve = com.directorx.editor.model.SpeedCurve(
                listOf(
                    com.directorx.editor.model.SpeedPoint(0f, 1f),
                    com.directorx.editor.model.SpeedPoint(1f, 2f),
                ),
            ),
        ))
        assertEquals(
            EntitlementFeature.ADVANCED_KEYFRAMES,
            ProjectEntitlementPolicy.firstUnavailableFeature(curved, SubscriptionTier.FREE),
        )
    }

    @Test
    fun importedMasteringPresetChainsRequireProForVideoAndAudioExport() {
        val engine = com.directorx.editor.engine.AudioMasteringEngine()
        val mastered = Track(
            type = TrackType.AUDIO,
            index = 0,
            clips = listOf(clip()),
            audioEffects = engine.buildEffectChain(engine.getPreset("podcast_voice")!!),
        )
        val project = listOf(mastered)
        assertEquals(
            EntitlementFeature.PROFESSIONAL_AUDIO,
            ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.FREE),
        )
        assertEquals(
            EntitlementFeature.PROFESSIONAL_AUDIO,
            ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.PLUS),
        )
        assertNull(ProjectEntitlementPolicy.firstUnavailableFeature(project, SubscriptionTier.PRO))
        assertEquals(
            EntitlementFeature.PROFESSIONAL_AUDIO,
            ProjectEntitlementPolicy.firstUnavailableAudioFeature(project, SubscriptionTier.FREE),
        )
        assertNull(ProjectEntitlementPolicy.firstUnavailableAudioFeature(project, SubscriptionTier.PRO))
    }
}
