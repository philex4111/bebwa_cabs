package co.ke.bebwacabs.services

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.Phonenumber

class InvalidPhoneNumberException : IllegalArgumentException("Enter a valid phone number")

class PhoneNumberNormalizer(
    private val defaultRegion: String = "KE",
    private val phoneNumberUtil: PhoneNumberUtil = PhoneNumberUtil.getInstance()
) {
    fun normalize(input: String): String {
        val parsed: Phonenumber.PhoneNumber = try {
            phoneNumberUtil.parse(input.trim(), defaultRegion)
        } catch (_: NumberParseException) {
            throw InvalidPhoneNumberException()
        }

        if (!phoneNumberUtil.isValidNumber(parsed)) {
            throw InvalidPhoneNumberException()
        }

        return phoneNumberUtil.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)
    }
}
