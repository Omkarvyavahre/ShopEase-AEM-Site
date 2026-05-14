$(document).ready(function() {

    $('a[data-asset-share-id="cmp-user-menu__logout-link"]').on('click', async function(e) {

        const AEM_LOGOUT_URI = '/system/sling/logout';

        e.preventDefault();
        e.stopPropagation();

        // delete CAF cookies
        deleteCookie('caf-coll');
        deleteCookie('caf-pref');
        deleteCookie('caf-ip-map');

        window.location.href = AEM_LOGOUT_URI;
    });
});