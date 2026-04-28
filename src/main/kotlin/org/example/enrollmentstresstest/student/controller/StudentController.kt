package org.example.enrollmentstresstest.student.controller

import org.example.enrollmentstresstest.student.dto.response.StudentResponse
import org.example.enrollmentstresstest.student.openapi.StudentApi
import org.example.enrollmentstresstest.student.service.StudentService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class StudentController(
    private val studentService: StudentService,
) : StudentApi {
    override fun getAllStudents(): ResponseEntity<List<StudentResponse>> {
        val students = studentService.getAllStudents()
        return ResponseEntity.ok(students)
    }

    override fun getStudentById(studentId: Long): ResponseEntity<StudentResponse> {
        val student = studentService.getStudentById(studentId)
        return ResponseEntity.ok(student)
    }

    override fun getStudentByStudentNo(studentNo: String): ResponseEntity<StudentResponse> {
        val student = studentService.getStudentByStudentNo(studentNo)
        return ResponseEntity.ok(student)
    }
}
