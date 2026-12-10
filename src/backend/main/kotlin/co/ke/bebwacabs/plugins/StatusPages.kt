package co.ke.bebwacabs.plugins

import co.ke.bebwacabs.services.AccountAlreadyExistsException
import co.ke.bebwacabs.services.InvalidAuthRequestException
import co.ke.bebwacabs.services.InvalidOtpException
import co.ke.bebwacabs.services.InvalidPhoneNumberException
import co.ke.bebwacabs.services.InvalidFareRequestException
import co.ke.bebwacabs.services.OtpDeliveryException
import co.ke.bebwacabs.services.OtpDeliveryNotConfiguredException
import co.ke.bebwacabs.repositories.OtpRequestRateLimitException
import co.ke.bebwacabs.services.FareTariffNotConfiguredException
import co.ke.bebwacabs.services.RoutingProviderNotConfiguredException
import co.ke.bebwacabs.services.RoutingProviderRequestFailedException
import co.ke.bebwacabs.services.TripUserNotFoundException
import co.ke.bebwacabs.services.TripNotFoundException
import co.ke.bebwacabs.services.TripForbiddenException
import co.ke.bebwacabs.services.InvalidTripRequestException
import co.ke.bebwacabs.services.InvalidTripTransitionException
import co.ke.bebwacabs.services.DriverAccountNotFoundException
import co.ke.bebwacabs.services.DriverAccountNotVerifiedException
import co.ke.bebwacabs.services.DriverAccountNotEligibleException
import co.ke.bebwacabs.services.DriverApplicationAlreadyExistsException
import co.ke.bebwacabs.services.DriverApplicationDetailsInUseException
import co.ke.bebwacabs.services.DriverApplicationNotFoundException
import co.ke.bebwacabs.services.DriverPiiProtectionNotConfiguredException
import co.ke.bebwacabs.services.InvalidDriverApplicationException
import co.ke.bebwacabs.services.DriverProfileNotFoundException
import co.ke.bebwacabs.services.DriverNotApprovedException
import co.ke.bebwacabs.services.DriverVehicleNotReadyException
import co.ke.bebwacabs.services.DriverNotOnlineException
import co.ke.bebwacabs.services.InvalidDriverLocationException
import co.ke.bebwacabs.services.InvalidDriverReviewException
import co.ke.bebwacabs.services.DriverApplicationAlreadyReviewedException
import co.ke.bebwacabs.services.DriverDocumentsExpiredException
import co.ke.bebwacabs.services.InvalidVehicleApplicationException
import co.ke.bebwacabs.services.VehicleApplicationAlreadyExistsException
import co.ke.bebwacabs.services.VehicleApplicationNotFoundException
import co.ke.bebwacabs.services.VehicleApplicationAlreadyReviewedException
import co.ke.bebwacabs.services.VehicleDocumentsExpiredException
import co.ke.bebwacabs.services.InvalidVehicleReviewException
import co.ke.bebwacabs.services.TripOfferNotFoundException
import co.ke.bebwacabs.services.TripOfferUnavailableException
import co.ke.bebwacabs.services.DriverDispatchNotReadyException
import co.ke.bebwacabs.services.DriverAlreadyHasActiveTripException
import co.ke.bebwacabs.services.TripOfferOutOfRangeException
import co.ke.bebwacabs.services.InvalidRidePinException
import co.ke.bebwacabs.services.RidePinVerificationFailedException
import co.ke.bebwacabs.services.RidePinAttemptsExceededException
import co.ke.bebwacabs.services.TripDriverForbiddenException
import co.ke.bebwacabs.services.InvalidTripProgressException
import co.ke.bebwacabs.services.InvalidTripCancellationException
import co.ke.bebwacabs.services.DriverWalletNotFoundException
import co.ke.bebwacabs.services.TripAlreadySettledException
import co.ke.bebwacabs.services.InvalidMpesaRequestException
import co.ke.bebwacabs.services.InvalidMpesaCallbackException
import co.ke.bebwacabs.services.TripPaymentForbiddenException
import co.ke.bebwacabs.services.MpesaFarePrecisionException
import co.ke.bebwacabs.services.MpesaPaymentAlreadyPendingException
import co.ke.bebwacabs.services.MpesaProviderNotConfiguredException
import co.ke.bebwacabs.services.DarajaRequestFailedException
import co.ke.bebwacabs.services.TripPaymentNotFoundException
import co.ke.bebwacabs.services.TripNotReadyForSettlementException
import co.ke.bebwacabs.services.InvalidScheduledTripRequestException
import co.ke.bebwacabs.services.ScheduledTripNotFoundException
import co.ke.bebwacabs.services.ScheduledTripInvalidStateException
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import kotlinx.serialization.Serializable

fun Application.configureStatusPages() {
    install(StatusPages) {
        exception<InvalidPhoneNumberException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_phone", "Enter a valid phone number"))
        }
        exception<InvalidAuthRequestException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_request", cause.message ?: "Invalid request"))
        }
        exception<AccountAlreadyExistsException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("account_exists", "An account already exists for these details"))
        }
        exception<InvalidOtpException> { call, _ ->
            call.respond(HttpStatusCode.Unauthorized, ApiError("invalid_verification_code", "The verification code is invalid or expired"))
        }
        exception<InvalidFareRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_coordinates", "Pickup and dropoff coordinates must be valid latitude and longitude values"))
        }
        exception<InvalidTripRequestException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_trip_request", cause.message ?: "Invalid trip request"))
        }
        exception<TripUserNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.Unauthorized, ApiError("invalid_user", "Authenticated user was not found"))
        }
        exception<TripNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, ApiError("trip_not_found", "Trip was not found"))
        }
        exception<TripForbiddenException> { call, _ ->
            call.respond(HttpStatusCode.Forbidden, ApiError("trip_forbidden", "You are not allowed to access this trip"))
        }
        exception<InvalidTripTransitionException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("invalid_trip_transition", "Trip cannot be cancelled in its current state"))
        }
        exception<InvalidTripCancellationException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_cancellation_reason", "Cancellation reason must be at most 500 characters"))
        }
        exception<InvalidScheduledTripRequestException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_scheduled_trip_request", cause.message ?: "Scheduled trip request is invalid"))
        }
        exception<ScheduledTripNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, ApiError("scheduled_trip_not_found", "Scheduled trip was not found"))
        }
        exception<ScheduledTripInvalidStateException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("scheduled_trip_not_cancellable", "Scheduled trip can no longer be cancelled"))
        }
        exception<DriverWalletNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, ApiError("wallet_not_found", "Driver wallet was not found"))
        }
        exception<TripAlreadySettledException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("trip_payment_already_settled", "Trip has already been paid using a different provider receipt"))
        }
        exception<InvalidMpesaRequestException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_mpesa_request", cause.message ?: "Invalid M-Pesa request"))
        }
        exception<InvalidMpesaCallbackException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_mpesa_callback", "M-Pesa callback is invalid"))
        }
        exception<TripPaymentNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, ApiError("trip_not_found", "Trip was not found"))
        }
        exception<TripPaymentForbiddenException> { call, _ ->
            call.respond(HttpStatusCode.Forbidden, ApiError("trip_payment_forbidden", "You are not allowed to pay for this trip"))
        }
        exception<TripNotReadyForSettlementException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("trip_not_payable", "Only completed, unpaid M-Pesa trips can be paid"))
        }
        exception<MpesaFarePrecisionException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("unsupported_fare_precision", "This fare cannot be charged as a whole KES amount"))
        }
        exception<MpesaPaymentAlreadyPendingException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("mpesa_payment_pending", "An M-Pesa payment attempt is already active"))
        }
        exception<MpesaProviderNotConfiguredException> { call, _ ->
            call.respond(HttpStatusCode.ServiceUnavailable, ApiError("mpesa_not_configured", "M-Pesa Daraja callback and credentials must be configured"))
        }
        exception<DarajaRequestFailedException> { call, _ ->
            call.respond(HttpStatusCode.BadGateway, ApiError("mpesa_provider_error", "M-Pesa could not confirm the request; check payment status before retrying"))
        }
        exception<TripOfferNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, ApiError("trip_offer_not_found", "Trip offer was not found"))
        }
        exception<TripOfferUnavailableException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("trip_offer_unavailable", "Trip has already been accepted or cancelled"))
        }
        exception<DriverDispatchNotReadyException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("driver_not_ready", "Go online with a current location and approved documents and vehicle before accepting trips"))
        }
        exception<DriverAlreadyHasActiveTripException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("driver_has_active_trip", "Finish your current trip before accepting another"))
        }
        exception<TripOfferOutOfRangeException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("trip_out_of_range", "Trip pickup is outside the driver's offer range"))
        }
        exception<TripDriverForbiddenException> { call, _ ->
            call.respond(HttpStatusCode.Forbidden, ApiError("trip_forbidden", "This trip is not assigned to the authenticated driver"))
        }
        exception<InvalidTripProgressException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("invalid_trip_transition", "Trip cannot move to that status from its current state"))
        }
        exception<InvalidRidePinException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_ride_pin", "Ride PIN must contain four digits"))
        }
        exception<RidePinVerificationFailedException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("ride_pin_mismatch", "Ride PIN is incorrect"))
        }
        exception<RidePinAttemptsExceededException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("ride_pin_locked", "Ride PIN verification is locked after five failed attempts"))
        }
        exception<InvalidDriverApplicationException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_driver_application", cause.message ?: "Invalid driver application"))
        }
        exception<DriverAccountNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.Unauthorized, ApiError("invalid_user", "Authenticated user was not found"))
        }
        exception<DriverAccountNotVerifiedException> { call, _ ->
            call.respond(HttpStatusCode.Forbidden, ApiError("phone_not_verified", "Verify your phone before applying as a driver"))
        }
        exception<DriverAccountNotEligibleException> { call, _ ->
            call.respond(HttpStatusCode.Forbidden, ApiError("driver_application_not_allowed", "This account cannot submit a driver application"))
        }
        exception<DriverApplicationAlreadyExistsException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("application_exists", "A driver application already exists"))
        }
        exception<DriverApplicationDetailsInUseException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("details_in_use", "Driver application details are already in use"))
        }
        exception<DriverApplicationNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, ApiError("application_not_found", "Driver application was not found"))
        }
        exception<DriverPiiProtectionNotConfiguredException> { call, _ ->
            call.respond(HttpStatusCode.ServiceUnavailable, ApiError("identity_protection_unavailable", "Driver identity protection is not configured"))
        }
        exception<DriverProfileNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, ApiError("driver_profile_not_found", "Driver profile was not found"))
        }
        exception<DriverNotApprovedException> { call, _ ->
            call.respond(HttpStatusCode.Forbidden, ApiError("driver_not_approved", "Driver account is not approved"))
        }
        exception<DriverVehicleNotReadyException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("vehicle_not_ready", "An approved vehicle with current documents is required to go online"))
        }
        exception<DriverNotOnlineException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("driver_offline", "Driver must be online to update location"))
        }
        exception<InvalidDriverLocationException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_location", "Valid latitude and longitude are required"))
        }
        exception<InvalidDriverReviewException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_review", cause.message ?: "Invalid review"))
        }
        exception<DriverApplicationAlreadyReviewedException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("application_already_reviewed", "Driver application is no longer pending"))
        }
        exception<DriverDocumentsExpiredException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("driver_documents_expired", "Driver documents have expired and cannot be approved"))
        }
        exception<InvalidVehicleApplicationException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_vehicle_application", cause.message ?: "Invalid vehicle application"))
        }
        exception<VehicleApplicationAlreadyExistsException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("vehicle_application_exists", "A vehicle application already exists or the plate is already registered"))
        }
        exception<VehicleApplicationNotFoundException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, ApiError("vehicle_application_not_found", "Vehicle application was not found"))
        }
        exception<VehicleApplicationAlreadyReviewedException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("vehicle_already_reviewed", "Vehicle application is no longer pending"))
        }
        exception<VehicleDocumentsExpiredException> { call, _ ->
            call.respond(HttpStatusCode.Conflict, ApiError("vehicle_documents_expired", "Vehicle insurance or inspection has expired"))
        }
        exception<InvalidVehicleReviewException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_vehicle_review", cause.message ?: "Invalid review"))
        }
        exception<OtpDeliveryNotConfiguredException> { call, _ ->
            call.respond(HttpStatusCode.ServiceUnavailable, ApiError("otp_delivery_unavailable", "OTP delivery is not configured"))
        }
        exception<OtpDeliveryException> { call, _ ->
            call.respond(HttpStatusCode.ServiceUnavailable, ApiError("otp_delivery_failed", "Could not send a verification code"))
        }
        exception<OtpRequestRateLimitException> { call, _ ->
            call.respond(HttpStatusCode.TooManyRequests, ApiError("otp_rate_limited", "Wait before requesting another verification code"))
        }
        exception<RoutingProviderNotConfiguredException> { call, _ ->
            call.respond(HttpStatusCode.ServiceUnavailable, ApiError("routing_unavailable", "A routing provider has not been configured"))
        }
        exception<RoutingProviderRequestFailedException> { call, _ ->
            call.respond(HttpStatusCode.BadGateway, ApiError("routing_provider_error", "The routing provider could not calculate this route"))
        }
        exception<FareTariffNotConfiguredException> { call, _ ->
            call.respond(HttpStatusCode.ServiceUnavailable, ApiError("fare_tariff_unavailable", "Fare rates have not been configured"))
        }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_request_body", "Request body is missing or invalid"))
        }
        exception<ContentTransformationException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError("invalid_request_body", "Request body is missing or invalid"))
        }
        exception<Throwable> { call, cause ->
            call.application.log.error("Unhandled request error", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ApiError("internal_server_error", "An unexpected error occurred")
            )
        }
    }
}

@Serializable
data class ApiError(val error: String, val message: String)
