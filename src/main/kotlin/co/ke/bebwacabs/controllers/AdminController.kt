package co.ke.bebwacabs.controllers

class AdminController(
    private val driverController: DriverController,
    private val vehicleController: VehicleController
) {
    suspend fun pendingDriverApplications() = driverController.pendingApplications()
    suspend fun driverApplication(driverId: Int) = driverController.reviewDetails(driverId).toDto()
    suspend fun reviewDriver(driverId: Int, adminUserId: Int, request: DriverReviewRequest) =
        driverController.review(driverId, adminUserId, request)
    suspend fun pendingVehicleApplications() = vehicleController.pending()
    suspend fun reviewVehicle(vehicleId: Int, adminUserId: Int, request: VehicleReviewRequest) =
        vehicleController.review(vehicleId, adminUserId, request)
}
