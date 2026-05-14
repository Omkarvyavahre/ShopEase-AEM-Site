
function login_externalButtonClick(param) {
    const qstring = login_getQueryStringToSend(param, true);
    location.href = '/conf/caf/services/redirect-oauth' + qstring;
}

function login_getQueryStringToSend(param, addParam) {
    let loc = getDeepLink();

    let qstring = '';
    if (addParam && param) {
        qstring = '?' + param;
    }

    let qs_loc = ((loc) ? 'loc=' + encodeURIComponent(loc) : '');
    if (qs_loc !== '') {
        if (qstring === '') {
            qstring = '?'
        }
        else {
            qstring += '&'
        }

        qstring += qs_loc;
    }

    return qstring;
}

function login_ssoButtonClick(param) {

    $(document).ready(function() {
        // Base path for the redirection.
        let basePath = '/conf/caf/services/redirect-saml';

        if (param) {
            basePath += "-" + param;
        }

        // Check if the current hostname starts with "test-"
        if (location.hostname.indexOf('.nbcuni.com') !== -1) {
            if ($('#use_caf_for_sso')?.text()?.trim()?.toLowerCase() === 'true') {
                // Prepend the protocol (e.g., "https:" or "http:") and the new hostname.
                basePath = 'https://creativeassets.nbcuni.com' + basePath;
            }
        }

        const qstring = login_getQueryStringToSend(param, false);
        // Build the complete URL, appending the 'loc' parameter if it exists.
        location.href = basePath + qstring;
    });

}

function login_regButtonClick(param) {
    if (param) {
        location.href = param;
    }
    else {
        location.href = 'register.html';
    }
}

function getDeepLink() {
    const params = new Proxy(new URLSearchParams(window.location.search), {
        get: (searchParams, prop) => searchParams.get(prop),
    });
    return params.loc;
}