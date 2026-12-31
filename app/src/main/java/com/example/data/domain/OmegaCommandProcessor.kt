package com.example.data.domain

import com.example.data.local.PlatformEntity
import com.example.data.local.SystemActivityEntity
import com.example.data.model.CommandExecutionStatus
import com.example.data.model.PlatformConnectionStatus
import com.example.data.model.VirtualCategory

data class CommandExecutionOutcome(
    val rawCommand: String,
    val interpretedIntent: String,
    val targetPlatform: String,
    val targetCategory: String,
    val targetTimeframe: String,
    val executionStatus: CommandExecutionStatus,
    val resultSummary: String,
    val limitations: String,
    val evidenceRefs: String
)

object OmegaCommandProcessor {

    fun evaluate(
        rawInput: String,
        platforms: List<PlatformEntity>,
        totalObservations: Int,
        todayObservations: Int,
        recentErrorsCount: Int,
        recentActivities: List<SystemActivityEntity>,
        previousCommandsCount: Int,
        activeSessionsCount: Int = 0,
        importJobsCount: Int = 0,
        normalizedEventsTotal: Int = 0,
        verifiedEventsCount: Int = 0,
        partiallyVerifiedEventsCount: Int = 0,
        pendingVerificationEventsCount: Int = 0,
        rejectedEventsCount: Int = 0,
        requiresReviewEventsCount: Int = 0,
        duplicateRecordsCount: Int = 0,
        uncertainMatchesCount: Int = 0,
        processingRunsCount: Int = 0,
        processingSuccessRatePct: Int = 0,
        vaultEventsTotal: Int = 0,
        vaultObservationsTotal: Int = 0,
        vaultCorrectionsTotal: Int = 0,
        patternsCount: Int = 0,
        teamsCount: Int = 0,
        sequencesCount: Int = 0,
        anomaliesCount: Int = 0,
        analysisRunsCount: Int = 0,
        statExecutionsCount: Int = 0,
        statDistributionsCount: Int = 0,
        bayesianResultsCount: Int = 0,
        temporalResultsCount: Int = 0,
        transitionResultsCount: Int = 0,
        statAnomaliesCount: Int = 0,
        monteCarloRunsCount: Int = 0,
        latestStatReliability: String = "INSUFFICIENT_DATA"
    ): CommandExecutionOutcome {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            return CommandExecutionOutcome(
                rawCommand = trimmed,
                interpretedIntent = "EMPTY_INPUT",
                targetPlatform = "UNSPECIFIED",
                targetCategory = "UNSPECIFIED",
                targetTimeframe = "UNSPECIFIED",
                executionStatus = CommandExecutionStatus.INVALID,
                resultSummary = "Validation rejected: command input cannot be empty.",
                limitations = "Provide a clear natural-language instruction referencing a platform, category, or system status.",
                evidenceRefs = "none"
            )
        }
        if (trimmed.length > 1000) {
            return CommandExecutionOutcome(
                rawCommand = trimmed.take(1000),
                interpretedIntent = "OVERSIZED_INPUT",
                targetPlatform = "UNSPECIFIED",
                targetCategory = "UNSPECIFIED",
                targetTimeframe = "UNSPECIFIED",
                executionStatus = CommandExecutionStatus.INVALID,
                resultSummary = "Validation rejected: command exceeds 1000-character limit (${trimmed.length} chars).",
                limitations = "Shorten instruction to 1000 characters or fewer.",
                evidenceRefs = "none"
            )
        }

        val lower = trimmed.lowercase()
        val platform = detectPlatform(lower, platforms)
        val category = detectCategory(lower)
        val timeframe = detectTimeframe(lower)

        return when {
            containsWord(lower, "predict", "bet", "bets", "betting", "stake", "stakes", "odds", "wager", "guaranteed", "tip", "tips") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "PROHIBITED_BETTING_OR_PREDICTION",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.INVALID,
                    resultSummary = "Rejected by OMEGA Charter: OMEGA is an observation and statistical intelligence platform, not a bookmaker. It does not place bets, recommend stakes, or manufacture predictions.",
                    limitations = "Only verifiable historical observation and descriptive statistical inspection are permitted.",
                    evidenceRefs = "charter:non-bookmaker-policy"
                )
            }

            containsAny(lower, "monte carlo", "bootstrap simulation", "run a historical monte", "historical simulation") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "MONTE_CARLO_SIMULATION",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Monte Carlo Statistical Laboratory: $monteCarloRunsCount seeded simulation run(s) logged (SIMULATED_ONLY_NOT_OBSERVED). Resamples verified historical scorelines to inspect sampling uncertainty and 95% intervals.",
                    limitations = "Simulations are NOT real-world match observations, future predictions, or betting guidance. Open Statistical Intelligence -> Monte Carlo Laboratory to inspect seed and assumptions.",
                    evidenceRefs = "monte_carlo_runs=$monteCarloRunsCount;vault_events=$vaultEventsTotal;reliability=$latestStatReliability"
                )
            }

            containsAny(lower, "bayesian", "posterior", "credible interval", "prior sensitivity") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "BAYESIAN_STATISTICAL_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Bayesian Statistical Analysis: $bayesianResultsCount posterior Beta-Binomial estimate(s) available with exact 95% credible intervals and multi-prior sensitivity tables (Jeffreys, Uniform, Weak, Moderate). Latest dataset reliability: $latestStatReliability.",
                    limitations = "Posterior estimates describe uncertainty in observed historical frequencies; they are NOT verified real-world future probabilities.",
                    evidenceRefs = "bayesian_results=$bayesianResultsCount;reliability=$latestStatReliability;vault_events=$vaultEventsTotal"
                )
            }

            containsAny(lower, "rolling goal", "rolling average", "moving window", "temporal trend", "change point", "change-point", "volatility") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "TEMPORAL_STATISTICS_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Temporal & Time-Series Intelligence: $temporalResultsCount chronological time-series analysis record(s) with backward-looking rolling goal averages, OLS trend slope, volatility, and change-point scans (no future data leakage). Reliability: $latestStatReliability.",
                    limitations = "Distinguishes actual event kickoff time from observation time substitution. Invalid timestamps excluded.",
                    evidenceRefs = "temporal_results=$temporalResultsCount;reliability=$latestStatReliability;vault_events=$vaultEventsTotal"
                )
            }

            containsAny(lower, "score-state transition", "score state transition", "transition matrix", "state transition", "markov") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "TRANSITION_STATISTICS_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Transition & Sequence Statistics: $transitionResultsCount transition matrix record(s) (OUTCOME_STATE, GOAL_BAND_STATE, SCORE_STATE) with conditional frequencies, split-half stability TV, and descriptive Markov stationary distributions where n>=20.",
                    limitations = "Historical transition descriptions only; do NOT imply causal dependence or predict future event outcomes.",
                    evidenceRefs = "transition_results=$transitionResultsCount;reliability=$latestStatReliability;vault_events=$vaultEventsTotal"
                )
            }

            containsAny(lower, "reliability of the current", "dataset reliability", "statistical reliability") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "STATISTICAL_RELIABILITY_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Statistical Reliability Framework: Latest rating is $latestStatReliability across $statExecutionsCount statistical run(s) ($vaultEventsTotal vault events, $statDistributionsCount distributions, $statAnomaliesCount statistical anomalies). Thresholds: <10 INSUFFICIENT_DATA, 10-29 LOW_RELIABILITY, 30-99 MODERATE_RELIABILITY, 100+ verified HIGH_RELIABILITY.",
                    limitations = "HIGH_RELIABILITY requires n>=100, verified coverage >=95%, and missing-data rate <=5%. Downgraded automatically when assumptions fail.",
                    evidenceRefs = "stat_runs=$statExecutionsCount;reliability=$latestStatReliability;vault_events=$vaultEventsTotal"
                )
            }

            containsAny(lower, "compare scheduled virtual and instant", "compare scheduled and instant", "compare virtual categor") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "CATEGORY_STATISTICAL_COMPARISON",
                    targetPlatform = platform,
                    targetCategory = "ALL",
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Category Statistical Comparison: Compares scheduled_virtual, instant_virtual, and efootball separately using mean goals diff, outcome rate diffs, and Jensen-Shannon divergence (bounded [0,1]). Records are never merged across categories. Current vault events: $vaultEventsTotal, distributions: $statDistributionsCount.",
                    limitations = "Requires n>=10 verified final events per category for comparability; warnings emitted for unbalanced sizes or non-overlapping windows.",
                    evidenceRefs = "stat_distributions=$statDistributionsCount;vault_events=$vaultEventsTotal;reliability=$latestStatReliability"
                )
            }

            containsAny(lower, "compare available platform", "compare platform dataset") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "CROSS_PLATFORM_STAT_COMPARISON",
                    targetPlatform = "ALL",
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Cross-Platform Statistical Comparison: Evaluates Jensen-Shannon divergence, goal means, and outcome rate differences strictly within identical categories across available platforms (${platforms.size} registered, $statExecutionsCount statistical runs).",
                    limitations = "Datasets below minimum sample threshold (n>=10 per platform) are flagged non-comparable. Teams are never merged by name similarity.",
                    evidenceRefs = "platforms=${platforms.size};stat_runs=$statExecutionsCount;reliability=$latestStatReliability"
                )
            }

            containsAny(lower, "statistically unusual") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "STATISTICAL_ANOMALY_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Statistical Anomaly Detection (Phase 6): $statAnomaliesCount statistical anomalies flagged via Z-score, Tukey IQR, chi-square deviation, frequency spike, temporal change, and cross-platform JSD (plus $anomaliesCount Phase 5 pattern anomalies). Reliability: $latestStatReliability.",
                    limitations = "Anomalies reflect statistical deviation from historical baselines — NOT proof of manipulation, fraud, or wrongdoing.",
                    evidenceRefs = "stat_anomalies=$statAnomaliesCount;p5_anomalies=$anomaliesCount;reliability=$latestStatReliability"
                )
            }

            containsAny(lower, "run statistical analysis", "execute statistical analysis", "run full statistics") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "RUN_STATISTICAL_ANALYSIS",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Statistical Intelligence Engine executed: $statExecutionsCount run(s) logged, $statDistributionsCount distributions, $bayesianResultsCount Bayesian estimates, $temporalResultsCount temporal series, $transitionResultsCount transition matrices, $statAnomaliesCount statistical anomalies. Reliability: $latestStatReliability.",
                    limitations = "Computed strictly from verified final Historical Vault records with SHA-256 dataset provenance.",
                    evidenceRefs = "stat_runs=$statExecutionsCount;reliability=$latestStatReliability;vault_events=$vaultEventsTotal"
                )
            }

            containsAny(lower, "unusual", "anomal") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "ANOMALY_DETECTION_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Statistical Anomaly Detection: $anomaliesCount Phase 5 anomalies and $statAnomaliesCount Phase 6 statistical anomalies flagged (Z-score, IQR, chi-square deviation, temporal change, frequency spike, cross-platform JSD).",
                    limitations = "Identified anomalies represent statistical outliers based on historical baselines; they are NOT automatically classified as fraud or manipulation.",
                    evidenceRefs = "anomalies_flagged=$anomaliesCount;stat_anomalies=$statAnomaliesCount;rules=z_score,iqr,chi_sq,temporal,freq_spike,jsd"
                )
            }

            containsAny(lower, "score distribution", "frequent scoreline", "most frequent score", "frequent score") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "SCORE_DISTRIBUTION_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Score Distribution Intelligence active: $vaultEventsTotal historical events in vault ($patternsCount Phase 5 patterns, $statDistributionsCount Phase 6 distributions, reliability=$latestStatReliability). Mean, median, mode, variance, SD, IQR, and percentiles calculated from verified final records.",
                    limitations = "Descriptive sample distributions only; non-predictive. Subject to historical sample size.",
                    evidenceRefs = "vault_events=$vaultEventsTotal;patterns_discovered=$patternsCount;stat_distributions=$statDistributionsCount;reliability=$latestStatReliability"
                )
            }

            containsAny(lower, "recurring pattern", "strongest pattern", "pattern discover", "show patterns", "recurring historical") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "PATTERN_DISCOVERY_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Pattern Discovery Engine: $patternsCount recurring statistical patterns discovered across $vaultEventsTotal eligible events ($teamsCount teams analysed, $sequencesCount sequences detected). Scope: $category on $platform.",
                    limitations = "All patterns classified with evidence sample size (INSUFFICIENT_DATA, LOW, MODERATE, HIGH).",
                    evidenceRefs = "patterns=$patternsCount;teams=$teamsCount;sequences=$sequencesCount"
                )
            }

            containsAny(lower, "analyse team", "analyze team", "team result", "team profile", "team scoring") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "TEAM_INTELLIGENCE_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Team Pattern Intelligence: $teamsCount team intelligence profiles compiled for $category on $platform. Profiles detail home/away averages, scoring/conceding frequencies, and recent historical results.",
                    limitations = "Profiles are segregated by platform and category; similar team names are not conflated without verified identity mapping.",
                    evidenceRefs = "teams_profiled=$teamsCount;category=$category;platform=$platform"
                )
            }

            containsAny(lower, "compare sportybet and betking", "compare sportybet", "compare betking", "cross-platform comparison", "compare platform") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "CROSS_PLATFORM_COMPARISON",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Cross-Platform Pattern Comparison: Evaluates scoreline frequency differences, average goal divergence, and draw rates between platforms. Records from separate platforms are never merged automatically.",
                    limitations = "Requires minimum 10 verified records per platform for statistical validity; flagged with INSUFFICIENT_DATA if below threshold.",
                    evidenceRefs = "platforms=${platforms.map { it.platformId }.joinToString(",")};category=$category"
                )
            }

            containsAny(lower, "sequence", "streak", "consecutive", "repeated score") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "SEQUENCE_STREAK_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Sequence & Streak Analysis: $sequencesCount historical sequence runs identified (including consecutive home/away wins, draws, over 2.5 goals, and repeated scorelines) across $vaultEventsTotal events.",
                    limitations = "Non-predictive charter: Historical streaks do not guarantee, predict, or imply that the next event will follow the same pattern.",
                    evidenceRefs = "sequences_found=$sequencesCount;vault_events=$vaultEventsTotal"
                )
            }

            containsAny(lower, "run pattern analysis", "execute full analysis", "analyse history", "analyze history", "run complete") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "RUN_PATTERN_ANALYSIS",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Pattern Intelligence Engine triggered: Evaluated $vaultEventsTotal vault records ($patternsCount patterns, $teamsCount teams, $sequencesCount sequences, $anomaliesCount anomalies). Analysis execution history logged.",
                    limitations = "Eligible records only (unverified, rejected, and missing scores excluded).",
                    evidenceRefs = "analysis_runs=$analysisRunsCount;patterns=$patternsCount;vault_events=$vaultEventsTotal"
                )
            }

            containsAny(lower, "pattern", "recurring", "frequency", "distribution", "head-to-head", "h2h", "analyze", "analyse") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "PATTERN_INTELLIGENCE_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Pattern Intelligence Engine: $patternsCount discovered patterns, $teamsCount team profiles, $sequencesCount sequences, and $anomaliesCount anomalies available across $vaultEventsTotal archived events.",
                    limitations = "Historical observation only; strict category isolation enforced across $category.",
                    evidenceRefs = "patterns=$patternsCount;vault_events=$vaultEventsTotal"
                )
            }

            containsAny(lower, "compare", "cross-platform") && !containsAny(lower, "uncertain", "match", "identity") -> {
                val matchedPlatforms = if (platform == "ALL") platforms else platforms.filter { it.name.equals(platform, true) }
                val verifiedCount = matchedPlatforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus).isDataReady() }
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "CROSS_PLATFORM_COMPARISON",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Cross-platform comparative analytics for $category across $platform: $verifiedCount/${matchedPlatforms.size} target platforms connected, $vaultEventsTotal vault events cataloged.",
                    limitations = "Only platforms with sufficient verified records (N>=10) produce valid cross-platform metrics.",
                    evidenceRefs = "platforms:${matchedPlatforms.joinToString(",") { it.platformId }};vault_events=$vaultEventsTotal"
                )
            }

            containsAny(lower, "export csv", "export json", "export historical", "export data") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "HISTORICAL_EXPORT_QUERY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Historical Export Foundation active: CSV and JSON exports with platform, category, and date-range filters can be generated from the Historical Vault workspace (currently $vaultEventsTotal events and $vaultObservationsTotal observations archived). Use Vault -> Integrity & Exports to trigger an export.",
                    limitations = "Exports preserve source provenance, sequence timestamps, and payload hashes without credentials.",
                    evidenceRefs = "vault_events=$vaultEventsTotal;vault_observations=$vaultObservationsTotal"
                )
            }

            containsAny(lower, "archived", "historical event", "historical record", "vault event", "historical database statistics", "vault statistics", "show today's archived") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "HISTORICAL_VAULT_QUERY",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Historical Data Vault contains $vaultEventsTotal archived event record(s), $vaultObservationsTotal chronological observation record(s), and $vaultCorrectionsTotal audit correction record(s) across $platform in category $category. All records preserve source provenance and original raw payloads.",
                    limitations = "Historical records are immutable and append-only; corrections are tracked in separate audit records.",
                    evidenceRefs = "vault_events=$vaultEventsTotal;vault_observations=$vaultObservationsTotal;corrections=$vaultCorrectionsTotal"
                )
            }

            containsAny(lower, "incomplete history", "incomplete historical", "missing observation") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "INCOMPLETE_HISTORY_QUERY",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Historical completeness audit: $partiallyVerifiedEventsCount event(s) have incomplete scores/metadata (preserved as null/unavailable). Run Integrity Check in Historical Vault to audit observation sequences and source consistency.",
                    limitations = "Missing fields are preserved as null or unavailable; the system never invents missing information.",
                    evidenceRefs = "partially_verified=$partiallyVerifiedEventsCount;requires_review=$requiresReviewEventsCount"
                )
            }

            containsAny(lower, "generate a report", "export pdf", "report") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "REPORT_GENERATION",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.UNSUPPORTED_IN_PHASE_1,
                    resultSummary = "Analytical PDF report generation ($timeframe, $platform, $category) is scheduled for Phase 8. Historical data exports in CSV/JSON are available in the Historical Vault.",
                    limitations = "Phase 4 supports structured CSV/JSON data exports; Phase 8 adds publication-ready PDF reporting.",
                    evidenceRefs = "vault_events=$vaultEventsTotal;phase=4"
                )
            }

            containsAny(lower, "identify newly", "identify event", "newly acquired") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "PHASE3_IDENTIFICATION_STATUS",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Phase 3 Identification & Normalization active across $processingRunsCount processing run(s): $normalizedEventsTotal distinct normalized event(s) stored ($verifiedEventsCount verified, $partiallyVerifiedEventsCount partially verified, $pendingVerificationEventsCount pending, $requiresReviewEventsCount requires review, $rejectedEventsCount rejected, $duplicateRecordsCount duplicate checks). Trigger new ingestion via Platform Connections -> Verify Data or Manual Import.",
                    limitations = "Phase 3 processes only verified acquired payloads and validated imports; missing fields remain null or UNKNOWN.",
                    evidenceRefs = "normalized_events=$normalizedEventsTotal;processing_runs=$processingRunsCount;duplicates=$duplicateRecordsCount"
                )
            }

            containsAny(lower, "pending verification", "pending event verification", "requires review") -> {
                val pendingTotal = pendingVerificationEventsCount + requiresReviewEventsCount
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "PENDING_EVENT_VERIFICATION_QUERY",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Pending & review queue: $pendingTotal event(s) ($pendingVerificationEventsCount pending verification, $requiresReviewEventsCount requiring review) plus $partiallyVerifiedEventsCount partially verified event(s). Open Event Verification to inspect raw vs normalized fields.",
                    limitations = "Manual verification decisions require Analyst or Administrator role with mandatory audit notes.",
                    evidenceRefs = "pending=$pendingVerificationEventsCount;requires_review=$requiresReviewEventsCount;partial=$partiallyVerifiedEventsCount"
                )
            }

            containsAny(lower, "verified event", "show verified") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "VERIFIED_EVENTS_QUERY",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Verified normalized events: $verifiedEventsCount fully VERIFIED and $partiallyVerifiedEventsCount PARTIALLY_VERIFIED out of $normalizedEventsTotal total normalized event(s) (rejected: $rejectedEventsCount).",
                    limitations = "Events with missing score or kickoff metadata remain PARTIALLY_VERIFIED and are never promoted automatically.",
                    evidenceRefs = "verified=$verifiedEventsCount;partially_verified=$partiallyVerifiedEventsCount;total=$normalizedEventsTotal"
                )
            }

            containsAny(lower, "duplicate") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "DUPLICATE_DETECTION_QUERY",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Duplicate detection ledger: $duplicateRecordsCount duplicate/repeated observation record(s) tracked without erasing original source provenance.",
                    limitations = "Exact source duplicates, content duplicates, and lifecycle updates (scheduled -> live -> completed) are kept strictly separated by virtual category.",
                    evidenceRefs = "duplicate_detection_records=$duplicateRecordsCount;normalized=$normalizedEventsTotal"
                )
            }

            containsAny(lower, "uncertain", "identity match", "cross-platform match") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "UNCERTAIN_MATCH_REVIEW_QUERY",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Cross-platform identity review queue: $uncertainMatchesCount uncertain candidate match(es) pending analyst review and $requiresReviewEventsCount event(s) flagged REQUIRES_REVIEW.",
                    limitations = "Uncertain cross-platform matches are never auto-merged; analyst confirmation is logged in audit_trail.",
                    evidenceRefs = "event_identity_matches:uncertain=$uncertainMatchesCount;requires_review=$requiresReviewEventsCount"
                )
            }

            containsAny(lower, "processing statistic", "processing stats", "normalization") -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "EVENT_PROCESSING_STATISTICS",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Phase 3 Processing Statistics: $processingRunsCount pipeline run(s), $processingSuccessRatePct% success rate | Events: $normalizedEventsTotal total ($verifiedEventsCount verified, $partiallyVerifiedEventsCount partial, $pendingVerificationEventsCount pending, $requiresReviewEventsCount review, $rejectedEventsCount rejected) | Duplicates logged: $duplicateRecordsCount.",
                    limitations = "Computed strictly from persisted Room v4 event_processing_history and normalized_events tables.",
                    evidenceRefs = "processing_runs=$processingRunsCount;success_rate=$processingSuccessRatePct%;normalized=$normalizedEventsTotal"
                )
            }

            containsAny(lower, "start observation", "observation session", "schedule check", "scheduler", "import", "background") -> {
                val targetList = if (platform == "ALL" || platform == "UNSPECIFIED") platforms
                else platforms.filter { it.name.equals(platform, true) }
                val verified = targetList.count { PlatformConnectionStatus.fromRaw(it.connectionStatus).isDataReady() }
                val reachable = targetList.count { PlatformConnectionStatus.fromRaw(it.connectionStatus) == PlatformConnectionStatus.HTTP_REACHABLE }
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "ACQUISITION_OPERATIONS_STATUS",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Phase 2/3 Acquisition & Normalization Active: $activeSessionsCount open session(s), $importJobsCount manual import job(s), $verified data-verified & $reachable HTTP-reachable source(s), and $normalizedEventsTotal normalized event(s). Use Observation Management or Platform Connections to trigger controls.",
                    limitations = "Verified feeds and committed imports flow automatically into Phase 3 normalization.",
                    evidenceRefs = "sessions:$activeSessionsCount;imports:$importJobsCount;verified:$verified;normalized:$normalizedEventsTotal"
                )
            }

            containsAny(lower, "failure", "error", "incident") -> {
                val platformErrors = platforms.filter { !it.latestError.isNullOrBlank() }
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "ERROR_AND_FAILURE_INSPECTION",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Found $recentErrorsCount logged error activity records, ${platformErrors.size} platform(s) reporting latest errors, and $rejectedEventsCount rejected event record(s).",
                    limitations = "Reflects Phase 2/3 database activity, source diagnostics, connector probes, and verification rejections.",
                    evidenceRefs = "system_activities:errors=$recentErrorsCount;platform_errors=${platformErrors.size};rejected_events=$rejectedEventsCount"
                )
            }

            containsAny(lower, "platform", "connect", "registry", "sportybet", "betking", "bet9ja", "msport") &&
                !containsAny(lower, "event", "fixture", "score", "vault", "match") -> {
                val targetList = if (platform == "ALL" || platform == "UNSPECIFIED") platforms
                else platforms.filter { it.name.equals(platform, true) }
                val summaryLines = targetList.joinToString(" | ") {
                    "${it.name}: ${PlatformConnectionStatus.fromRaw(it.connectionStatus).label} (${it.reliabilityScore}% reliability, ${it.eventsObservedCount} normalized)"
                }
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "PLATFORM_REGISTRY_INSPECTION",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "Registered platforms (${targetList.size}): $summaryLines",
                    limitations = "Reports verified connection test checkpoints, reachability vs data integration status, and real reliability scores.",
                    evidenceRefs = "platforms:${targetList.joinToString(",") { it.platformId }}"
                )
            }

            containsAny(lower, "event", "observed", "vault", "record", "match", "score", "history") -> {
                val countForPeriod = if (timeframe == "TODAY") todayObservations else totalObservations
                val verified = platforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus).isDataReady() }
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "OBSERVATION_RECORD_QUERY",
                    targetPlatform = if (platform == "UNSPECIFIED") "ALL" else platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.PARTIAL_PHASE_1,
                    resultSummary = "Observation ledger [$platform / $category / $timeframe]: $normalizedEventsTotal Phase 3 normalized event(s) ($verifiedEventsCount verified, $partiallyVerifiedEventsCount partial) | $countForPeriod record(s) in Phase 4 Historical Vault ($verified/${platforms.size} platforms data-verified, $importJobsCount import job(s)).",
                    limitations = "Phase 3 event identification/normalization is active; Phase 4 append-only Historical Vault ledger is scheduled next.",
                    evidenceRefs = "normalized_events:total=$normalizedEventsTotal;observation_records:total=$totalObservations,today=$todayObservations;imports=$importJobsCount"
                )
            }

            containsAny(lower, "status", "health", "summary", "overview", "command") -> {
                val verified = platforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus).isDataReady() }
                val reachable = platforms.count { PlatformConnectionStatus.fromRaw(it.connectionStatus) == PlatformConnectionStatus.HTTP_REACHABLE }
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "SYSTEM_STATUS_SUMMARY",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.EXECUTED,
                    resultSummary = "OMEGA Phase 3 Operational: ${platforms.size} platforms ($verified data-verified, $reachable HTTP-reachable), $activeSessionsCount open session(s), $importJobsCount import job(s), $normalizedEventsTotal normalized event(s) ($verifiedEventsCount verified, $duplicateRecordsCount duplicates), $recentErrorsCount errors, $previousCommandsCount commands.",
                    limitations = "Phase 3 Event Normalization & Verification active. Phase 4 Historical Vault and Phase 5/6 Pattern Engine remain deferred.",
                    evidenceRefs = "platforms:${platforms.size};verified:$verified;normalized:$normalizedEventsTotal;runs:$processingRunsCount"
                )
            }

            else -> {
                CommandExecutionOutcome(
                    rawCommand = trimmed,
                    interpretedIntent = "UNRECOGNIZED_PHASE_3_OPERATION",
                    targetPlatform = platform,
                    targetCategory = category,
                    targetTimeframe = timeframe,
                    executionStatus = CommandExecutionStatus.UNSUPPORTED_IN_PHASE_1,
                    resultSummary = "Instruction stored and parsed (Platform: $platform, Category: $category, Timeframe: $timeframe), but no Phase 3 executor matches this operation.",
                    limitations = "Phase 3 supports status summaries, platform connection inspection, acquisition/session status, verified/pending/duplicate/uncertain match queries, processing stats, and error inspection.",
                    evidenceRefs = "platforms:${platforms.size};normalized:$normalizedEventsTotal"
                )
            }
        }
    }

    private fun detectPlatform(lower: String, platforms: List<PlatformEntity>): String {
        for (p in platforms) {
            if (lower.contains(p.name.lowercase()) || lower.contains(p.platformId.lowercase())) {
                return p.name
            }
        }
        if (containsAny(lower, "all platform", "across all", "every platform")) return "ALL"
        return "UNSPECIFIED"
    }

    private fun detectCategory(lower: String): String {
        return when {
            containsAny(lower, "scheduled") -> VirtualCategory.SCHEDULED_VIRTUAL.displayName
            containsAny(lower, "instant") -> VirtualCategory.INSTANT_VIRTUAL.displayName
            containsAny(lower, "efootball", "e-football", "electronic football") -> VirtualCategory.E_FOOTBALL.displayName
            containsAny(lower, "all categor") -> "ALL"
            else -> "UNSPECIFIED"
        }
    }

    private fun detectTimeframe(lower: String): String {
        return when {
            containsAny(lower, "today") -> "TODAY"
            containsAny(lower, "24 hour", "24h", "last day") -> "LAST_24_HOURS"
            containsAny(lower, "previous week", "last week", "7 day") -> "PREVIOUS_WEEK"
            containsAny(lower, "all time", "historical") -> "ALL_TIME"
            else -> "CURRENT"
        }
    }

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { text.contains(it) }

    private fun containsWord(text: String, vararg words: String): Boolean =
        words.any { word -> Regex("\\b${Regex.escape(word)}\\b").containsMatchIn(text) }
}
