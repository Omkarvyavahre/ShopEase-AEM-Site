const tagsCookieName = 'caf-tags-clicked';

function setTagsChangedEvent() {
    $(document).ready(function () {

        $(document).on('change', '.checkbox.caf-facet input', function () {

            const labelText = getTagValueText($(this));

            const sectionText = getTagSectionTitle($(this));

            // get all checked filters
            let json = scrapeCheckedFilters() || {};

            json.tag = {[sectionText]: labelText};

            if ($(this).is(":checked")) {
                json.tag.action = 'checked';
            } else {
                json.tag.action = 'unchecked';
            }

            setCookie(tagsCookieName, JSON.stringify(json));

            invokeSearchInitiationAfterGettingSearchResultsDLE();
        });
    });
}

function getTagsValueFromCookieAndDelete() {

    const cookieVal = getCookie(tagsCookieName);

    if (cookieVal) {
        deleteCookie(tagsCookieName);
        return JSON.parse(cookieVal);
    }

    return null;
}

$(document).ready(function() {
    setTagsChangedEvent()
});