(function ($, Coral) {
    $(document).on("foundation-contentloaded", function () {
        const multifieldSelector = "coral-multifield[data-granite-coral-multifield-name='./profile/caf-groups-expiration-overrides']";

        $(multifieldSelector).each(function () {
            const multifield = this;
            const groupItems = multifield.querySelectorAll("coral-multifield-item");

            groupItems.forEach(function (item) {
                const groupIdInput = item.querySelector("input[name$='caf:group-id']");
                const defaultDaysInput = item.querySelector("input[name$='caf:default-expiration-days']");

                if (groupIdInput && defaultDaysInput) {
                    const groupId = groupIdInput.value;

                    fetch("/conf/caf/services/groups-expiration?groupId=" + encodeURIComponent(groupId))
                        .then(res => res.json())
                        .then(data => {
                            let value = null;
                            if (data.overrideExpirationDays != null) {
                                value = data.overrideExpirationDays;
                            } else if (data.defaultExpirationDays != null) {
                                value = data.defaultExpirationDays;
                            }

                            if (value !== null) {
                                defaultDaysInput.value = value;
                            }
                        })
                        .catch(err => console.warn("Failed to fetch expiration days for " + groupId, err));
                }
            });
        });
    });
})(Granite.$, Coral);
