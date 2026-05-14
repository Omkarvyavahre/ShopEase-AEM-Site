(function ($, $document) {
    $document.on("foundation-contentloaded", function () {
        const $field = $(".js-caf-default-expiration");

        if ($field.length) {
            fetch("/conf/caf/services/groups-expiration")
                .then((response) => response.json())
                .then((data) => {
                    if (data && data.defaultExpirationDays !== undefined) {
                        $field.val(data.defaultExpirationDays);
                    }
                });
        }
    });
})(Granite.$, jQuery(document));
