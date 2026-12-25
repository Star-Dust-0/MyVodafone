package io.github.stardust.myvodafone.domain.model

/**
 * What kind of line the reading describes, inferred from the allowances and the plan name.
 *
 * <p>It replaces the old assumption that anything that was not flexes was a prepaid line, which made
 * a real data SIM look like a prepaid phone line and produced "شريحة بيانات غير متاحة" on it.
 */
enum class LineType {
    /** Flexes, the mixed phone line his number is. */
    FLEX,

    /** A data SIM: internet allowances and no voice or flex allowance at all. */
    DATA_SIM,

    /** A postpaid line: allowances reported under a plan. */
    POSTPAID,

    /** Nothing but a money balance. */
    PREPAID_BALANCE_ONLY
}
