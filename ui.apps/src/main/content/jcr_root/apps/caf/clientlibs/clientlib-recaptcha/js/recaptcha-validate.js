function checkCaptcha() {

    // get token from google
    const recaptchaToken = grecaptcha.getResponse();

    if (recaptchaToken.length === 0) {
        // Show error message if CAPTCHA is not completed
        document.querySelector(".error-recaptcha").classList.remove("hidden");
        return false;
    }

    // Hide the error message if CAPTCHA is valid
    document.querySelector(".error-recaptcha").classList.add("hidden");

    return recaptchaToken;
}

function onRecaptchaSuccess() {
    // Enable submit button when reCAPTCHA is successfully completed
    document.getElementById("regButton").disabled = false;
}

$(document).ready(function () {
    // Ensure the submit button is disabled on page load
    if ($('#recaptcha').length > 0) {
        $("#regButton").prop("disabled", true);
    }
});