package com.schneidermayer.reset.tracker

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.schneidermayer.reset.R
import com.schneidermayer.reset.domain.CompanionCue
import com.schneidermayer.reset.domain.CueLine
import com.schneidermayer.reset.ui.elapsedLabel

/**
 * The line Rilo says for [cue], or null when it stays silent. [spoken] writes a duration in
 * full words, because screen readers spell out the units of the compact form letter by letter.
 */
@Composable
fun companionText(cue: CompanionCue, spoken: Boolean = false): String? = when (cue.line) {
    null -> null
    CueLine.HELLO -> stringResource(R.string.rilo_hello, stringResource(R.string.rilo_name))
    CueLine.FIRST -> stringResource(R.string.rilo_first)
    CueLine.STEADY_1 -> stringResource(R.string.rilo_steady_1)
    CueLine.STEADY_2 -> stringResource(R.string.rilo_steady_2)
    CueLine.STEADY_3 -> stringResource(R.string.rilo_steady_3)
    CueLine.CLOSE -> cue.milestone?.let { stringResource(R.string.rilo_close, milestoneLabel(it)) }
    CueLine.REACHED -> cue.milestone?.let { stringResource(R.string.rilo_reached, milestoneLabel(it)) }
    CueLine.RESTART -> stringResource(R.string.rilo_restart)
    CueLine.RESTART_TOTAL -> (cue.seconds ?: 0).let {
        stringResource(R.string.rilo_restart_total, if (spoken) elapsedLabel(it) else compactTrackerDuration(it))
    }
    CueLine.SCHEDULED -> stringResource(R.string.rilo_scheduled)
    CueLine.RECORD -> stringResource(R.string.rilo_record)
    CueLine.GOAL -> stringResource(R.string.rilo_goal)
    CueLine.NIGHT -> stringResource(R.string.rilo_night)
}
