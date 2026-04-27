package org.example.enrollmentstresstest.enrollment.dto.response

data class TimetableResponse(
    val studentId: Long,
    val totalCredits: Int,
    val entries: List<TimetableEntry>,
)
