package org.example.enrollmentstresstest.common.exception

interface DomainBusinessException {
    val errorCode: ErrorCode
    val message: String?
}
