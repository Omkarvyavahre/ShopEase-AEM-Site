function getCookie(name) {
    // Split cookie string and get all individual name=value pairs in an array
    const cookieArr = document.cookie.split(";");

    // Loop through the array elements
    for (let i = 0; i < cookieArr.length; i++) {
        const cookiePair = cookieArr[i].split("=");

        /* Removing whitespace at the beginning of the cookie name
                and compare it with the given string */
        if (name === cookiePair[0].trim()) {
            // Decode the cookie value and return
            return decodeURIComponent(cookiePair[1]);
        }
    }

    // Return null if not found
    return null;
}

function setCookie(name, value, daysToLive) {
    // Encode value to escape semicolons, commas, and whitespace
    let cookie = name + "=" + encodeURIComponent(value) + ";path=/";

    // If daysToLive is provided, add the expiration date
    if (daysToLive) {
        const date = new Date();
        date.setTime(date.getTime() + daysToLive * 24 * 60 * 60 * 1000);
        cookie += ";expires=" + date.toUTCString();
    }

    document.cookie = cookie;
}

function cookieExists(name) {
    return document.cookie.split('; ').some(cookie => cookie.startsWith(name + '='));
}

function deleteCookie(name) {
    document.cookie = name + "=;path=/;expires=Thu, 01 Jan 1970 00:00:00 GMT";
}