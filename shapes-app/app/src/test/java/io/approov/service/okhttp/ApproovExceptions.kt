package io.approov.service.okhttp

import java.io.IOException

// Stand-ins for the Approov service layer exceptions, with the same names, so the tests run before the
// service layer is added to the app. Outcome matches them by class name.

open class ApproovException(message: String) : IOException(message)

class ApproovNetworkException(message: String) : ApproovException(message)

class ApproovRejectionException(message: String, private val arc: String, private val rejectionReasons: String?) :
    ApproovException(message) {
    fun getARC(): String = arc
    fun getRejectionReasons(): String? = rejectionReasons
}
