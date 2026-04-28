package org.example.enrollmentstresstest.enrollment.service

import org.example.enrollmentstresstest.course.repository.CourseScheduleRepository
import org.example.enrollmentstresstest.enrollment.dto.response.TimetableEntry
import org.example.enrollmentstresstest.enrollment.dto.response.TimetableResponse
import org.example.enrollmentstresstest.enrollment.repository.EnrollmentRepository
import org.example.enrollmentstresstest.student.exception.StudentException
import org.example.enrollmentstresstest.student.service.StudentService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class TimetableService(
    private val studentService: StudentService,
    private val enrollmentRepository: EnrollmentRepository,
    private val courseScheduleRepository: CourseScheduleRepository,
) {
    @Transactional(readOnly = true)
    fun getTimetable(studentId: Long): TimetableResponse {
        if (!studentService.existsById(studentId)) {
            throw StudentException.NotFound(studentId)
        }

        val totalCredits = enrollmentRepository.sumCreditsByStudentId(studentId)
        val schedules = courseScheduleRepository.findByStudentEnrollments(studentId)

        val entries =
            schedules
                .map { TimetableEntry.from(it) }
                .sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))

        return TimetableResponse(
            studentId = studentId,
            totalCredits = totalCredits,
            entries = entries,
        )
    }
}
