$(document).ready(function () {

    const siteId = 'caf';

    // spinner
    var spinner = $('#circle-loader');
    $("#cafregistration").on("submit", function (event) {
        event.preventDefault();
    });

    // select box
    $("select").on("click", function () {

        $(this).parent(".select-box").toggleClass("open");

    });

    $(document).mouseup(function (e) {
        var container = $(".select-box");

        if (container.has(e.target).length === 0) {
            container.removeClass("open");
        }
    });


    $("select").on("change", function () {

        var selection = $(this).find("option:selected").text(),
            labelFor = $(this).attr("id"),
            label = $("[for='" + labelFor + "']");
        label.addClass("selected");
        labelDesc = label.find(".label-desc");
        labelDesc.html(selection);
        labelDesc.addClass("selected");
    });

    // validation
    (function () {
        "use strict";

        const userAction = async () => {

            var valid = false;
            valid = checkEmail();
            valid = checkFirstName() ? valid : false;
            valid = checkLastName() ? valid : false;
            valid = checkCompany() ? valid : false;
            valid = checkJobTitle() ? valid : false;
            valid = checkPhone() ? valid : false;
            valid = checkCountry() ? valid : false;

            let recaptchaToken = null;
            const hasRecaptcha = $('#recaptcha').length > 0;

            if (hasRecaptcha) {
                recaptchaToken = checkCaptcha();
                valid = recaptchaToken ? valid : false;
            }

            if (valid) {

                spinner.show();

                const formBody = new FormData();
                formBody.append('email', document.querySelector("#email").value);
                formBody.append('givenName', document.querySelector("#firstname").value);
                formBody.append('familyName', document.querySelector("#lastname").value);
                formBody.append('companyName', document.querySelector("#company").value);
                formBody.append('contractNumber', document.querySelector("#contractnumber").value);
                formBody.append('jobRole', document.querySelector("#jobtitle").value);
                formBody.append('phoneNumber', document.querySelector("#phone").value);
                formBody.append('country', document.querySelector("#country").value);
                formBody.append('hostname', location.hostname);
                formBody.append('site', siteId);

                if (hasRecaptcha) {
                    formBody.append('recaptchaToken', recaptchaToken);
                }

                const response = await fetch('/conf/caf/services/public/register', {
                    method: 'POST',
                    body: formBody
                });
                const responseJson = await response.json();

                var submittedText;
                var submittedDiv = document.querySelector('.submitted');
                if (responseJson.msg === "success") {
                    let allFields = document.querySelectorAll(".field");
                    allFields.forEach((item) => item.classList.add("hidden"));
                    submittedText = "Thank you, your request has been received. We will contact you once your registration request has been processed.";

                    var button = document.querySelector('.nbu-btn');
                    $(submittedDiv).removeClass("red");
                    $(button).addClass('hidden');
                    $('#recaptcha')?.addClass('hidden');

                } else {
                    submittedText = "There was an error with your submission, please try again. If the error persists, please contact NBCU support." +
                        "<br />&nbsp;<br>" +
                        "Error message: " + responseJson.msg +
                        "<br />&nbsp;<br>";

                    $(submittedDiv).addClass("red");

                    if (hasRecaptcha) {
                        $('#regButton').prop('disabled', true);
                        grecaptcha.reset();
                    }
                }


                $(submittedDiv).html(submittedText);
                $(submittedDiv).removeClass("hidden");

                spinner.hide();
            }
        }

        document.querySelector("#regButton").addEventListener('click', userAction);

        function checkFirstName() {
            const input = document.querySelector(".firstname"),
                error = document.querySelector(".error-firstname");

            if (input.value === '') {
                error.classList.remove("hidden");
                return false;
            }
            error.classList.add("hidden");
            return true;
        }

        function checkLastName() {
            const input = document.querySelector(".lastname"),
                error = document.querySelector(".error-lastname");
            if (input.value === '') {
                error.classList.remove("hidden");
                return false;
            }

            error.classList.add("hidden");
            return true;
        }

        function checkCompany() {
            const input = document.querySelector(".companyname"),
                error = document.querySelector(".error-company");
            if (input.value === '') {
                error.classList.remove("hidden");
                return false;
            }

            error.classList.add("hidden");
            return true;
        }

        function checkJobTitle() {
            const input = document.querySelector(".jobtitle"),
                error = document.querySelector(".error-job-title");
            if (input.value === '') {
                error.classList.remove("hidden");
                return false;
            }

            error.classList.add("hidden");
            return true;
        }

        function checkPhone() {
            const input = document.querySelector(".phone"),
                error = document.querySelector(".error-phone");
            const phonePattern = /^[\+]?[0-9]?[0-9]?[0-9]?\s?[(|\.]?[0-9]{3}[)]?[-\s\.]?[0-9]{3}[-\s\.]?[0-9]{4,6}$/gm;
            if (!input.value.match(phonePattern)) {
                error.classList.remove("hidden");
                return false;
            }

            error.classList.add("hidden");
            return true;
        }

        function checkCountry() {
            const input = document.querySelector("#country"),
                error = document.querySelector(".error-country");
            if (input.value === '') {
                error.classList.remove("hidden");
                return false;
            }

            error.classList.add("hidden");
            return true;
        }
    }());
});