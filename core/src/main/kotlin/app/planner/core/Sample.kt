package app.planner.core

import java.time.DayOfWeek.*
import java.time.LocalTime

/** Class 6s timetable (5-year Integrated M.Tech CSE, LH CSE 02), read from 5Y6A.pdf. Used to seed a first install. */
object Sample {
    private fun t(s: String) = LocalTime.parse(s)

    val periods = listOf(
        Period(0, t("08:00"), t("08:45")),
        Period(1, t("08:45"), t("09:30")),
        Period(2, t("09:50"), t("10:35")),
        Period(3, t("10:35"), t("11:20")),
        Period(4, t("11:20"), t("12:05")),
        Period(5, t("13:05"), t("13:50"), joinsPrevious = false), // after lunch
        Period(6, t("14:10"), t("14:55")),
        Period(7, t("14:55"), t("15:40")),
    )

    val subjects = listOf(
        Subject("1601", "ICS1601", "Automata and Formal Languages", "Automata", "Dr. E. Selvam"),
        Subject("1602", "ICS1602", "Introduction to IoT", "IoT", "Dr. K. R. Sarath Chandaran"),
        Subject("1603", "ICS1603", "Distributed Systems Design", "Distributed Sys", "Dr. H. Shahul Hamead"),
        Subject("1604", "ICS1604", "Big Data Management", "Big Data", "Dr. Y. V. Lokeswari"),
        Subject("1661", "ICS1661", "Competitive Programming", "Comp. Programming", "Dr. S. M. Dhanya, Dr. J. Anusha", "System Programming Lab"),
        Subject("1662", "ICS1662", "Computer Vision", "Computer Vision", "Dr. Nilu R Salim"),
        Subject("OE1", "OE1", "Open Elective I", "Open Elective"),
        // The two labs swap days between batches; this week is batch 1 (see LabBatch).
        Subject("1611", "ICS1611", "IoT Design Laboratory", "IoT Lab", "Dr. K. R. Sarath Chandaran", "MPC Lab", isLab = true),
        Subject("1612", "ICS1612", "Big Data Management Laboratory", "Big Data Lab", "Dr. Y. V. Lokeswari", "Computing Lab 5", isLab = true),
        Subject("TUT", "TUT", "Tutorial", "Tutorial", counted = false),
        Subject("SELF", "SELF", "Self learning", "Self learning", counted = false),
        Subject("LIB", "LIB", "Library", "Library", counted = false),
        Subject("MEN", "MEN", "Mentor hour", "Mentor hour", counted = false),
    ).associateBy { it.id }

    val week = WeekTemplate(
        periods,
        mapOf(
            MONDAY to listOf("1601", "1603", "OE1", "OE1", "1604", "1602", "1662", "MEN"),
            TUESDAY to listOf("OE1", "OE1", "1601", "1604", "1662", "1611", "1611", "1611"),
            WEDNESDAY to listOf("1602", "1601", "1604", "TUT", "SELF", "1661", "1661", "LIB"),
            THURSDAY to listOf("1603", "1602", "1612", "1612", "1612", "1603", "TUT", "SELF"),
            FRIDAY to listOf("1604", "1662", "1602", "1661", "1601", "TUT", "TUT", "TUT"),
        ),
    )
}
