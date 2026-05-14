function checkEmail() {
    const input = document.querySelector(".email"),
        error = document.querySelector(".error-email");

    let email = input.value;
    if (email.endsWith("_ulh")) {
        email = email.substring(0, email.length() - 4);
    }

    const emailPattern = /^(?=\S)(?=\S{1,256}$)(?=\S)(?=[^@]*@[A-Za-z0-9.-]{1,253}\.[a-zA-Z]{2,})(?!@)[a-zA-Z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;
    if (!email.match(emailPattern)) {
        error.classList.remove("hidden");
        return false;
    }

    error.classList.add("hidden");
    return true;
}
