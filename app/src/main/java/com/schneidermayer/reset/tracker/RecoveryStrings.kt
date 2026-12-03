package com.schneidermayer.reset.tracker

import androidx.annotation.StringRes
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.RecoveryStage

@StringRes
internal fun recoveryTitle(stage: RecoveryStage): Int = when (stage) {
    RecoveryStage.NICOTINE_PULSE -> R.string.recovery_nicotine_pulse_title
    RecoveryStage.NICOTINE_MONOXIDE -> R.string.recovery_nicotine_monoxide_title
    RecoveryStage.NICOTINE_SENSES -> R.string.recovery_nicotine_senses_title
    RecoveryStage.NICOTINE_BREATHING -> R.string.recovery_nicotine_breathing_title
    RecoveryStage.NICOTINE_PEAK -> R.string.recovery_nicotine_peak_title
    RecoveryStage.NICOTINE_CIRCULATION -> R.string.recovery_nicotine_circulation_title
    RecoveryStage.NICOTINE_WITHDRAWAL -> R.string.recovery_nicotine_withdrawal_title
    RecoveryStage.NICOTINE_ODDS -> R.string.recovery_nicotine_odds_title
    RecoveryStage.NICOTINE_MOOD -> R.string.recovery_nicotine_mood_title
    RecoveryStage.NICOTINE_RECEPTORS -> R.string.recovery_nicotine_receptors_title
    RecoveryStage.NICOTINE_LUNGS -> R.string.recovery_nicotine_lungs_title
    RecoveryStage.NICOTINE_HEART -> R.string.recovery_nicotine_heart_title
    RecoveryStage.NICOTINE_LUNG_CANCER -> R.string.recovery_nicotine_lung_cancer_title
    RecoveryStage.NICOTINE_HEART_NORMAL -> R.string.recovery_nicotine_heart_normal_title
    RecoveryStage.ALCOHOL_ONSET -> R.string.recovery_alcohol_onset_title
    RecoveryStage.ALCOHOL_PEAK -> R.string.recovery_alcohol_peak_title
    RecoveryStage.ALCOHOL_GREY_MATTER -> R.string.recovery_alcohol_grey_matter_title
    RecoveryStage.ALCOHOL_BLOOD_PRESSURE -> R.string.recovery_alcohol_blood_pressure_title
    RecoveryStage.ALCOHOL_ENERGY -> R.string.recovery_alcohol_energy_title
    RecoveryStage.ALCOHOL_LIVER -> R.string.recovery_alcohol_liver_title
    RecoveryStage.ALCOHOL_CORTEX -> R.string.recovery_alcohol_cortex_title
    RecoveryStage.ALCOHOL_CANCER -> R.string.recovery_alcohol_cancer_title
    RecoveryStage.CANNABIS_ONSET -> R.string.recovery_cannabis_onset_title
    RecoveryStage.CANNABIS_RECEPTORS_START -> R.string.recovery_cannabis_receptors_start_title
    RecoveryStage.CANNABIS_PEAK -> R.string.recovery_cannabis_peak_title
    RecoveryStage.CANNABIS_MEMORY -> R.string.recovery_cannabis_memory_title
    RecoveryStage.CANNABIS_PHYSICAL -> R.string.recovery_cannabis_physical_title
    RecoveryStage.CANNABIS_EASES -> R.string.recovery_cannabis_eases_title
    RecoveryStage.CANNABIS_RECEPTORS -> R.string.recovery_cannabis_receptors_title
    RecoveryStage.CAFFEINE_ONSET -> R.string.recovery_caffeine_onset_title
    RecoveryStage.CAFFEINE_SLEEP -> R.string.recovery_caffeine_sleep_title
    RecoveryStage.CAFFEINE_PEAK -> R.string.recovery_caffeine_peak_title
    RecoveryStage.CAFFEINE_OVER -> R.string.recovery_caffeine_over_title
    RecoveryStage.CAFFEINE_ALERT -> R.string.recovery_caffeine_alert_title
    RecoveryStage.SUGAR_TEETH -> R.string.recovery_sugar_teeth_title
    RecoveryStage.SUGAR_METABOLIC -> R.string.recovery_sugar_metabolic_title
    RecoveryStage.SUGAR_BLOOD -> R.string.recovery_sugar_blood_title
    RecoveryStage.SUGAR_SWEETNESS -> R.string.recovery_sugar_sweetness_title
    RecoveryStage.SUGAR_CRAVINGS -> R.string.recovery_sugar_cravings_title
    RecoveryStage.SOCIAL_WELLBEING -> R.string.recovery_social_wellbeing_title
    RecoveryStage.SOCIAL_SLEEP -> R.string.recovery_social_sleep_title
    RecoveryStage.SOCIAL_ATTENTION -> R.string.recovery_social_attention_title
    RecoveryStage.SOCIAL_LONELINESS -> R.string.recovery_social_loneliness_title
    RecoveryStage.SOCIAL_PULL -> R.string.recovery_social_pull_title
    RecoveryStage.SOCIAL_ROUTINE -> R.string.recovery_routine_title
    RecoveryStage.GAMBLING_URGES -> R.string.recovery_gambling_urges_title
    RecoveryStage.GAMBLING_PHYSICAL -> R.string.recovery_gambling_physical_title
    RecoveryStage.GAMBLING_ROUTINE -> R.string.recovery_routine_title
    RecoveryStage.GAMBLING_EARLY_REMISSION -> R.string.recovery_gambling_early_remission_title
    RecoveryStage.GAMBLING_SUSTAINED_REMISSION -> R.string.recovery_gambling_sustained_remission_title
    RecoveryStage.CUSTOM_ROUTINE -> R.string.recovery_routine_title
}

@StringRes
internal fun recoveryText(stage: RecoveryStage): Int = when (stage) {
    RecoveryStage.NICOTINE_PULSE -> R.string.recovery_nicotine_pulse_text
    RecoveryStage.NICOTINE_MONOXIDE -> R.string.recovery_nicotine_monoxide_text
    RecoveryStage.NICOTINE_SENSES -> R.string.recovery_nicotine_senses_text
    RecoveryStage.NICOTINE_BREATHING -> R.string.recovery_nicotine_breathing_text
    RecoveryStage.NICOTINE_PEAK -> R.string.recovery_nicotine_peak_text
    RecoveryStage.NICOTINE_CIRCULATION -> R.string.recovery_nicotine_circulation_text
    RecoveryStage.NICOTINE_WITHDRAWAL -> R.string.recovery_nicotine_withdrawal_text
    RecoveryStage.NICOTINE_ODDS -> R.string.recovery_nicotine_odds_text
    RecoveryStage.NICOTINE_MOOD -> R.string.recovery_nicotine_mood_text
    RecoveryStage.NICOTINE_RECEPTORS -> R.string.recovery_nicotine_receptors_text
    RecoveryStage.NICOTINE_LUNGS -> R.string.recovery_nicotine_lungs_text
    RecoveryStage.NICOTINE_HEART -> R.string.recovery_nicotine_heart_text
    RecoveryStage.NICOTINE_LUNG_CANCER -> R.string.recovery_nicotine_lung_cancer_text
    RecoveryStage.NICOTINE_HEART_NORMAL -> R.string.recovery_nicotine_heart_normal_text
    RecoveryStage.ALCOHOL_ONSET -> R.string.recovery_alcohol_onset_text
    RecoveryStage.ALCOHOL_PEAK -> R.string.recovery_alcohol_peak_text
    RecoveryStage.ALCOHOL_GREY_MATTER -> R.string.recovery_alcohol_grey_matter_text
    RecoveryStage.ALCOHOL_BLOOD_PRESSURE -> R.string.recovery_alcohol_blood_pressure_text
    RecoveryStage.ALCOHOL_ENERGY -> R.string.recovery_alcohol_energy_text
    RecoveryStage.ALCOHOL_LIVER -> R.string.recovery_alcohol_liver_text
    RecoveryStage.ALCOHOL_CORTEX -> R.string.recovery_alcohol_cortex_text
    RecoveryStage.ALCOHOL_CANCER -> R.string.recovery_alcohol_cancer_text
    RecoveryStage.CANNABIS_ONSET -> R.string.recovery_cannabis_onset_text
    RecoveryStage.CANNABIS_RECEPTORS_START -> R.string.recovery_cannabis_receptors_start_text
    RecoveryStage.CANNABIS_PEAK -> R.string.recovery_cannabis_peak_text
    RecoveryStage.CANNABIS_MEMORY -> R.string.recovery_cannabis_memory_text
    RecoveryStage.CANNABIS_PHYSICAL -> R.string.recovery_cannabis_physical_text
    RecoveryStage.CANNABIS_EASES -> R.string.recovery_cannabis_eases_text
    RecoveryStage.CANNABIS_RECEPTORS -> R.string.recovery_cannabis_receptors_text
    RecoveryStage.CAFFEINE_ONSET -> R.string.recovery_caffeine_onset_text
    RecoveryStage.CAFFEINE_SLEEP -> R.string.recovery_caffeine_sleep_text
    RecoveryStage.CAFFEINE_PEAK -> R.string.recovery_caffeine_peak_text
    RecoveryStage.CAFFEINE_OVER -> R.string.recovery_caffeine_over_text
    RecoveryStage.CAFFEINE_ALERT -> R.string.recovery_caffeine_alert_text
    RecoveryStage.SUGAR_TEETH -> R.string.recovery_sugar_teeth_text
    RecoveryStage.SUGAR_METABOLIC -> R.string.recovery_sugar_metabolic_text
    RecoveryStage.SUGAR_BLOOD -> R.string.recovery_sugar_blood_text
    RecoveryStage.SUGAR_SWEETNESS -> R.string.recovery_sugar_sweetness_text
    RecoveryStage.SUGAR_CRAVINGS -> R.string.recovery_sugar_cravings_text
    RecoveryStage.SOCIAL_WELLBEING -> R.string.recovery_social_wellbeing_text
    RecoveryStage.SOCIAL_SLEEP -> R.string.recovery_social_sleep_text
    RecoveryStage.SOCIAL_ATTENTION -> R.string.recovery_social_attention_text
    RecoveryStage.SOCIAL_LONELINESS -> R.string.recovery_social_loneliness_text
    RecoveryStage.SOCIAL_PULL -> R.string.recovery_social_pull_text
    RecoveryStage.SOCIAL_ROUTINE -> R.string.recovery_routine_text
    RecoveryStage.GAMBLING_URGES -> R.string.recovery_gambling_urges_text
    RecoveryStage.GAMBLING_PHYSICAL -> R.string.recovery_gambling_physical_text
    RecoveryStage.GAMBLING_ROUTINE -> R.string.recovery_routine_text
    RecoveryStage.GAMBLING_EARLY_REMISSION -> R.string.recovery_gambling_early_remission_text
    RecoveryStage.GAMBLING_SUSTAINED_REMISSION -> R.string.recovery_gambling_sustained_remission_text
    RecoveryStage.CUSTOM_ROUTINE -> R.string.recovery_routine_text
}
