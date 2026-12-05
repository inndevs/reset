package com.inndevs.reset.domain

enum class RecoveryArea { BODY, BRAIN, MIND }

/** Published source behind a recovery stage. Labels are citations and stay untranslated. */
enum class RecoverySource(val label: String, val url: String) {
    WHO_TOBACCO("WHO — Tobacco cessation", "https://www.who.int/news-room/questions-and-answers/item/tobacco-health-benefits-of-smoking-cessation"),
    NHS_WALES_SMOKING("NHS 111 Wales", "https://111.wales.nhs.uk/livewell/QuitSmokingTimeline/"),
    NCI_WITHDRAWAL("National Cancer Institute", "https://www.cancer.gov/about-cancer/causes-prevention/risk/tobacco/withdrawal-fact-sheet"),
    NHS_WITHDRAWAL("NHS — Nicotine withdrawal", "https://www.nhs.uk/better-health/quit-smoking/staying-smoke-free/managing-nicotine-withdrawal-symptoms/"),
    TAYLOR_2014("Taylor et al., BMJ 2014", "https://doi.org/10.1136/bmj.g1151"),
    COSGROVE_2009("Cosgrove et al., Arch Gen Psychiatry 2009", "https://doi.org/10.1001/archgenpsychiatry.2009.41"),
    NHS_SMOKING_BENEFITS("NHS — Benefits of quitting smoking", "https://www.nhs.uk/better-health/quit-smoking/why-quit-smoking/benefits-of-quitting-smoking/"),
    NHS_ALCOHOL("NHS — Alcohol use disorder", "https://www.nhs.uk/conditions/alcohol-use-disorder/"),
    MEDLINEPLUS_ALCOHOL("MedlinePlus", "https://medlineplus.gov/ency/article/000764.htm"),
    VAN_EIJK_2013("van Eijk et al., Alcohol Clin Exp Res 2013", "https://doi.org/10.1111/j.1530-0277.2012.01853.x"),
    MEHTA_2018("Mehta et al., BMJ Open 2018", "https://doi.org/10.1136/bmjopen-2017-020673"),
    SUSSEX_2019("University of Sussex, 2019", "https://www.sussex.ac.uk/broadcast/read/47131"),
    NHS_LIVER("NHS — Alcohol-related liver disease", "https://www.nhs.uk/conditions/alcohol-related-liver-disease-arld/"),
    DURAZZO_2024("Durazzo et al., Alcohol 2024", "https://doi.org/10.1016/j.alcohol.2023.08.011"),
    GAPSTUR_2023("Gapstur et al., N Engl J Med 2023", "https://doi.org/10.1056/NEJMsr2306723"),
    CONNOR_2022("Connor et al., Addiction 2022", "https://doi.org/10.1111/add.15743"),
    DSOUZA_2016("D'Souza et al., Biol Psychiatry Cogn Neurosci Neuroimaging 2016", "https://doi.org/10.1016/j.bpsc.2015.09.008"),
    BONNET_2017("Bonnet & Preuss, Subst Abuse Rehabil 2017", "https://doi.org/10.2147/SAR.S109576"),
    SCHUSTER_2018("Schuster et al., J Clin Psychiatry 2018", "https://doi.org/10.4088/JCP.17m11977"),
    BUDNEY_2003("Budney et al., J Abnorm Psychol 2003", "https://doi.org/10.1037/0021-843x.112.3.393"),
    HIRVONEN_2012("Hirvonen et al., Mol Psychiatry 2012", "https://doi.org/10.1038/mp.2011.82"),
    JULIANO_2004("Juliano & Griffiths, Psychopharmacology 2004", "https://doi.org/10.1007/s00213-004-2000-x"),
    GARDINER_2023("Gardiner et al., Sleep Med Rev 2023", "https://doi.org/10.1016/j.smrv.2023.101764"),
    ROGERS_2010("Rogers et al., Neuropsychopharmacology 2010", "https://doi.org/10.1038/npp.2010.71"),
    WHO_SUGARS("WHO — Sugars and dental caries", "https://www.who.int/news-room/fact-sheets/detail/sugars-and-dental-caries"),
    LUSTIG_2016("Lustig et al., Obesity 2016", "https://doi.org/10.1002/oby.21371"),
    TE_MORENGA_2014("Te Morenga et al., Am J Clin Nutr 2014", "https://doi.org/10.3945/ajcn.113.081521"),
    WISE_2016("Wise et al., Am J Clin Nutr 2016", "https://doi.org/10.3945/ajcn.115.112300"),
    KAHATHUDUWA_2017("Kahathuduwa et al., Obes Rev 2017", "https://doi.org/10.1111/obr.12566"),
    LAMBERT_2022("Lambert et al., Cyberpsychol Behav Soc Netw 2022", "https://doi.org/10.1089/cyber.2021.0324"),
    GRAHAM_2021("Graham et al., Cyberpsychol Behav Soc Netw 2021", "https://doi.org/10.1089/cyber.2020.0217"),
    CASTELO_2025("Castelo et al., PNAS Nexus 2025", "https://doi.org/10.1093/pnasnexus/pgaf017"),
    HUNT_2018("Hunt et al., J Soc Clin Psychol 2018", "https://doi.org/10.1521/jscp.2018.37.10.751"),
    ALLCOTT_2020("Allcott et al., Am Econ Rev 2020", "https://doi.org/10.1257/aer.20190658"),
    LALLY_2010("Lally et al., Eur J Soc Psychol 2010", "https://doi.org/10.1002/ejsp.674"),
    APA_GAMBLING("American Psychiatric Association", "https://www.psychiatry.org/patients-families/gambling-disorder/what-is-gambling-disorder"),
    ROSENTHAL_1992("Rosenthal & Lesieur, Am J Addict 1992", "https://doi.org/10.1111/j.1521-0391.1992.tb00020.x"),
    DSM_5("DSM-5-TR", "https://doi.org/10.1176/appi.books.9780890425787"),
    STAVRO_2013("Stavro et al., Addict Biol 2013", "https://doi.org/10.1111/j.1369-1600.2011.00418.x"),
    SCOTT_2018("Scott et al., JAMA Psychiatry 2018", "https://doi.org/10.1001/jamapsychiatry.2018.0335"),
    BOLLA_2010("Bolla et al., Sleep Med 2010", "https://doi.org/10.1016/j.sleep.2010.02.013"),
    HANSON_2010("Hanson et al., Addict Behav 2010", "https://doi.org/10.1016/j.addbeh.2010.06.012"),
    BOSKER_2013("Bosker et al., PLoS One 2013", "https://doi.org/10.1371/journal.pone.0053127"),
    SCHREINER_2012("Schreiner & Dunn, Exp Clin Psychopharmacol 2012", "https://doi.org/10.1037/a0029117"),
    JACOBUS_2017("Jacobus et al., Psychopharmacology 2017", "https://doi.org/10.1007/s00213-017-4725-3"),
    HSER_2017("Hser et al., J Subst Abuse Treat 2017", "https://doi.org/10.1016/j.jsat.2017.07.012"),
    HANCOX_2015("Hancox et al., Eur Respir J 2015", "https://doi.org/10.1183/09031936.00228914"),
    YUCEL_2016("Yücel et al., Transl Psychiatry 2016", "https://doi.org/10.1038/tp.2015.201"),
    SCHWIMMER_2019("Schwimmer et al., JAMA 2019", "https://doi.org/10.1001/jama.2018.20579"),
}

/**
 * What research describes at a given time after stopping. Stages are general
 * population findings with references to the original sources.
 */
enum class RecoveryStage(
    val category: Category,
    val afterSeconds: Long,
    val area: RecoveryArea,
    val source: RecoverySource,
) {
    NICOTINE_PULSE(Category.NICOTINE, 20 * MINUTE, RecoveryArea.BODY, RecoverySource.WHO_TOBACCO),
    NICOTINE_MONOXIDE(Category.NICOTINE, 8 * HOUR, RecoveryArea.BODY, RecoverySource.NHS_WALES_SMOKING),
    NICOTINE_SENSES(Category.NICOTINE, 2 * SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.NHS_WALES_SMOKING),
    NICOTINE_BREATHING(Category.NICOTINE, 3 * SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.NHS_WALES_SMOKING),
    NICOTINE_PEAK(Category.NICOTINE, 3 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.NCI_WITHDRAWAL),
    NICOTINE_CIRCULATION(Category.NICOTINE, 2 * WEEK, RecoveryArea.BODY, RecoverySource.WHO_TOBACCO),
    NICOTINE_WITHDRAWAL(Category.NICOTINE, 4 * WEEK, RecoveryArea.BRAIN, RecoverySource.NHS_WITHDRAWAL),
    NICOTINE_ODDS(Category.NICOTINE, 4 * WEEK, RecoveryArea.MIND, RecoverySource.NHS_WITHDRAWAL),
    NICOTINE_MOOD(Category.NICOTINE, 6 * WEEK, RecoveryArea.MIND, RecoverySource.TAYLOR_2014),
    NICOTINE_RECEPTORS(Category.NICOTINE, 12 * WEEK, RecoveryArea.BRAIN, RecoverySource.COSGROVE_2009),
    NICOTINE_LUNGS(Category.NICOTINE, 90 * SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.NHS_WALES_SMOKING),
    NICOTINE_HEART(Category.NICOTINE, YEAR, RecoveryArea.BODY, RecoverySource.NHS_SMOKING_BENEFITS),
    NICOTINE_STROKE(Category.NICOTINE, 5 * YEAR, RecoveryArea.BODY, RecoverySource.WHO_TOBACCO),
    NICOTINE_LUNG_CANCER(Category.NICOTINE, 10 * YEAR, RecoveryArea.BODY, RecoverySource.NHS_SMOKING_BENEFITS),
    NICOTINE_CANCERS(Category.NICOTINE, 10 * YEAR, RecoveryArea.BODY, RecoverySource.WHO_TOBACCO),
    NICOTINE_HEART_NORMAL(Category.NICOTINE, 15 * YEAR, RecoveryArea.BODY, RecoverySource.NHS_SMOKING_BENEFITS),

    ALCOHOL_ONSET(Category.ALCOHOL, 6 * HOUR, RecoveryArea.BODY, RecoverySource.NHS_ALCOHOL),
    ALCOHOL_PEAK(Category.ALCOHOL, 3 * SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.MEDLINEPLUS_ALCOHOL),
    ALCOHOL_GREY_MATTER(Category.ALCOHOL, 2 * WEEK, RecoveryArea.BRAIN, RecoverySource.VAN_EIJK_2013),
    ALCOHOL_BLOOD_PRESSURE(Category.ALCOHOL, 30 * SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.MEHTA_2018),
    ALCOHOL_ENERGY(Category.ALCOHOL, 30 * SECONDS_PER_DAY, RecoveryArea.MIND, RecoverySource.SUSSEX_2019),
    ALCOHOL_LIVER(Category.ALCOHOL, 90 * SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.NHS_LIVER),
    ALCOHOL_CORTEX(Category.ALCOHOL, 210 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.DURAZZO_2024),
    ALCOHOL_COGNITION(Category.ALCOHOL, YEAR, RecoveryArea.BRAIN, RecoverySource.STAVRO_2013),
    ALCOHOL_CANCER(Category.ALCOHOL, 5 * YEAR, RecoveryArea.BODY, RecoverySource.GAPSTUR_2023),

    CANNABIS_ONSET(Category.CANNABIS, SECONDS_PER_DAY, RecoveryArea.MIND, RecoverySource.CONNOR_2022),
    CANNABIS_RECEPTORS_START(Category.CANNABIS, 2 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.DSOUZA_2016),
    CANNABIS_THINKING(Category.CANNABIS, 3 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.SCOTT_2018),
    CANNABIS_PEAK(Category.CANNABIS, 6 * SECONDS_PER_DAY, RecoveryArea.MIND, RecoverySource.BONNET_2017),
    CANNABIS_MEMORY(Category.CANNABIS, WEEK, RecoveryArea.BRAIN, RecoverySource.SCHUSTER_2018),
    CANNABIS_PHYSICAL(Category.CANNABIS, 2 * WEEK, RecoveryArea.BODY, RecoverySource.BUDNEY_2003),
    CANNABIS_SLEEP_ADJUSTS(Category.CANNABIS, 2 * WEEK, RecoveryArea.BODY, RecoverySource.BOLLA_2010),
    CANNABIS_EASES(Category.CANNABIS, 3 * WEEK, RecoveryArea.MIND, RecoverySource.BONNET_2017),
    CANNABIS_WORKING_MEMORY(Category.CANNABIS, 3 * WEEK, RecoveryArea.BRAIN, RecoverySource.HANSON_2010),
    CANNABIS_COORDINATION(Category.CANNABIS, 3 * WEEK, RecoveryArea.BODY, RecoverySource.BOSKER_2013),
    CANNABIS_COGNITION(Category.CANNABIS, 25 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.SCHREINER_2012),
    CANNABIS_RECEPTORS(Category.CANNABIS, 4 * WEEK, RecoveryArea.BRAIN, RecoverySource.HIRVONEN_2012),
    CANNABIS_SLEEP_MOOD(Category.CANNABIS, 4 * WEEK, RecoveryArea.MIND, RecoverySource.JACOBUS_2017),
    CANNABIS_ANXIETY(Category.CANNABIS, 12 * WEEK, RecoveryArea.MIND, RecoverySource.HSER_2017),
    CANNABIS_LUNGS(Category.CANNABIS, YEAR, RecoveryArea.BODY, RecoverySource.HANCOX_2015),
    CANNABIS_HIPPOCAMPUS(Category.CANNABIS, 2 * YEAR, RecoveryArea.BRAIN, RecoverySource.YUCEL_2016),

    CAFFEINE_ONSET(Category.CAFFEINE, 12 * HOUR, RecoveryArea.BRAIN, RecoverySource.JULIANO_2004),
    CAFFEINE_SLEEP(Category.CAFFEINE, SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.GARDINER_2023),
    CAFFEINE_PEAK(Category.CAFFEINE, 2 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.JULIANO_2004),
    CAFFEINE_OVER(Category.CAFFEINE, 9 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.JULIANO_2004),
    CAFFEINE_ALERT(Category.CAFFEINE, 2 * WEEK, RecoveryArea.MIND, RecoverySource.ROGERS_2010),

    SUGAR_TEETH(Category.SUGAR, SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.WHO_SUGARS),
    SUGAR_METABOLIC(Category.SUGAR, 9 * SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.LUSTIG_2016),
    SUGAR_BLOOD(Category.SUGAR, 8 * WEEK, RecoveryArea.BODY, RecoverySource.TE_MORENGA_2014),
    SUGAR_LIVER(Category.SUGAR, 8 * WEEK, RecoveryArea.BODY, RecoverySource.SCHWIMMER_2019),
    SUGAR_SWEETNESS(Category.SUGAR, 60 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.WISE_2016),
    SUGAR_CRAVINGS(Category.SUGAR, 12 * WEEK, RecoveryArea.MIND, RecoverySource.KAHATHUDUWA_2017),

    SOCIAL_WELLBEING(Category.SOCIAL_MEDIA, WEEK, RecoveryArea.MIND, RecoverySource.LAMBERT_2022),
    SOCIAL_SLEEP(Category.SOCIAL_MEDIA, WEEK, RecoveryArea.BODY, RecoverySource.GRAHAM_2021),
    SOCIAL_ATTENTION(Category.SOCIAL_MEDIA, 2 * WEEK, RecoveryArea.BRAIN, RecoverySource.CASTELO_2025),
    SOCIAL_LONELINESS(Category.SOCIAL_MEDIA, 3 * WEEK, RecoveryArea.MIND, RecoverySource.HUNT_2018),
    SOCIAL_PULL(Category.SOCIAL_MEDIA, 4 * WEEK, RecoveryArea.MIND, RecoverySource.ALLCOTT_2020),
    SOCIAL_ROUTINE(Category.SOCIAL_MEDIA, 66 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.LALLY_2010),

    GAMBLING_URGES(Category.GAMBLING, SECONDS_PER_DAY, RecoveryArea.MIND, RecoverySource.APA_GAMBLING),
    GAMBLING_PHYSICAL(Category.GAMBLING, 2 * SECONDS_PER_DAY, RecoveryArea.BODY, RecoverySource.ROSENTHAL_1992),
    GAMBLING_ROUTINE(Category.GAMBLING, 66 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.LALLY_2010),
    GAMBLING_EARLY_REMISSION(Category.GAMBLING, 90 * SECONDS_PER_DAY, RecoveryArea.MIND, RecoverySource.DSM_5),
    GAMBLING_SUSTAINED_REMISSION(Category.GAMBLING, YEAR, RecoveryArea.MIND, RecoverySource.DSM_5),

    CUSTOM_ROUTINE(Category.CUSTOM, 66 * SECONDS_PER_DAY, RecoveryArea.BRAIN, RecoverySource.LALLY_2010),
}

data class RecoveryProgress(
    val stages: List<RecoveryStage>,
    val reachedCount: Int,
    val latest: RecoveryStage?,
    val next: RecoveryStage?,
    val fraction: Float,
)

private const val MINUTE = 60L
private const val HOUR = 3_600L
private const val WEEK = 7 * SECONDS_PER_DAY
private const val YEAR = 365 * SECONDS_PER_DAY

private val stagesByCategory: Map<Category, List<RecoveryStage>> = Category.entries.associateWith { category ->
    RecoveryStage.entries.filter { it.category == category }.sortedBy { it.afterSeconds }
}

fun recoveryStages(category: Category): List<RecoveryStage> = stagesByCategory.getValue(category)

fun recoveryProgress(category: Category, elapsedSeconds: Long): RecoveryProgress {
    val stages = recoveryStages(category)
    val reached = stages.count { it.afterSeconds <= elapsedSeconds }
    val latest = stages.getOrNull(reached - 1)
    val next = stages.getOrNull(reached)
    val from = latest?.afterSeconds ?: 0L
    val fraction = when {
        next == null -> if (stages.isEmpty()) 0f else 1f
        else -> ((elapsedSeconds - from).toDouble() / (next.afterSeconds - from)).coerceIn(0.0, 1.0).toFloat()
    }
    return RecoveryProgress(stages, reached, latest, next, fraction)
}
