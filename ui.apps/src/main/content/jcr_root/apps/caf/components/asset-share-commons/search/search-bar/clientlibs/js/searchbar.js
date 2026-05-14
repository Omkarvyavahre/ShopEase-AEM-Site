$(document).ready(function() {

    const textboxid = $("#caf-search-submit-button").attr("pid");
    const textbox = $("#" + textboxid);
    const nlpCookie = "doNLP";

    let formId = $(textbox).attr("form");


    $("#" + formId).on("submit", function (e) {
        e.preventDefault();
        e.stopPropagation();
    });


    $(textbox).keydown(function (e) {
        if (e.keyCode === 13) {
            e.preventDefault();
            doSearch();
            return false;
        }
    });


    $(textbox).keyup(function (e) {
        if (!isAnnouncementsPage()) {
            var search = $(this).val();

            if (search !== "") {
                $(textbox).autocomplete(
                    {
                        source: "/conf/caf/services/suggestions.json?search=" + search
                    },
                    {
                        autoFocus: false,
                        minLength: 3
                    });
            }
        }
    });

    $("#caf-search-submit-button").click(function () {
        doSearch();
    });

    // On page load, restore checkboxes using pre-existing getCookie
    $("#cbx-ai-search").each(function () {
        const checkboxValue = $(this).val();
        const cookieValue = getCookie(nlpCookie);

        if (cookieValue === "true") {
            $(this).prop("checked", true);
        }
    });

    // On checkbox click
    $("#cbx-ai-search").on("click", function () {
        const checkboxValue = $(this).val();
        const isChecked = $(this).is(":checked");

        // Example: cookie name is based on value
        setCookie(nlpCookie, isChecked);
    });

    async function doSearch() {
        let fulltext = $(textbox).val();

        if (fulltext !== '') {

            // show loader (from caf base clientlib)
            showCAFLoader();

            window.location = await constructSearchUrl(fulltext);
        }
    }

    // Function to construct the new URL
    async function constructSearchUrl(fulltext) {
        // Get the current URL
        const currentUrl = window.location.href;

        const doNLP = getDoNLP();

        // Parse the URL
        let url = new URL(currentUrl);

        // Remove the "fulltext" query parameter if it exists
        url.searchParams.delete('fulltext');

        // Get the existing query string without "fulltext"
        const queryString = url.search;

        // Replace the URI up to the first .html with the specified text
        let newPath = '';

        if (isAnnouncementsPage()) {
            newPath = '/content/asset-share-commons/' + cafGetLocale() + '/announcements.html';
        } else if (doNLP) {
            newPath = await getNLPSearchUri(encodeURIComponent(fulltext));
        } else {
            newPath = '/content/asset-share-commons/' + cafGetLocale() + '/search.html';
        }

        if (!doNLP) {
            const ftQS = 'fulltext=' + encodeURIComponent(fulltext)
            if (url.search) {
                newPath += queryString + '&' + ftQS;
            } else {
                newPath += '?' + ftQS;
            }
        }

        return newPath;
    }

    function getDoNLP() {
        return $(".ai-search").length > 0 && getCookie(nlpCookie) === 'true';
    }

    function isAnnouncementsPage() {
        return (window.location.href.indexOf('/announcements.html') !== -1);
    }

    async function getNLPSearchUri(userPrompt) {

        showCAFLoader();

        const endpoint = "/conf/caf/services/get-nlp-search";

        const response = await fetch(endpoint, {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify({
                p: userPrompt
            })
        });

        if (!response.ok) {
            hideCAFLoader();
            const error = await response.text();
            throw new Error(`error: ${error}`);
        }

        const data = await response.json();

        let uri = reconcileASCQueryWithDOM(data?.uri?.trim());

        uri += '&userPrompt=' + userPrompt;

        return uri;
    }

    /**
     * Reconcile Asset Share Commons query numeric prefixes with DOM checkboxes.
     * - Fixes "{group}_group.propertyvalues.property|operation|{index}_values"
     * - Uses DOM name prefixes for group and value index
     *
     * @param {string} uri - full URL or path with query, e.g. "/content/.../search.html?...".
     * @param {Element|Document} scope - container to search for checkboxes (defaults to document).
     * @returns {string} - updated URL with corrected prefixes.
     */
    function reconcileASCQueryWithDOM(uri, scope = document) {
        const u = new URL(uri, window.location.origin);

        // 1) Build DOM lookups
        const inputs = Array.from(scope.querySelectorAll('input[type="checkbox"][name*="_group.propertyvalues"][data-caf-tag-property]'));

        // property (normalized) -> groupNumber (string)
        const propertyToGroup = new Map();

        // property|value (normalized) -> valueIndex (string)
        const propValToIndex = new Map();

        // Helpers
        const norm = s => decodeURIComponent(String(s || '')).replace(/\+/g, ' ').trim().toLowerCase();
        const encode = s => encodeURIComponent(s);
        const getGroupFromName = name => {
            // "16_group.propertyvalues.25_values" -> "16"
            const m = /^(\d+)_group\.propertyvalues/.exec(name);
            return m ? m[1] : null;
        };
        const getValueIndexFromName = name => {
            // "16_group.propertyvalues.25_values" -> "25"
            const m = /^\d+_group\.propertyvalues\.(\d+)_values$/.exec(name);
            return m ? m[1] : null;
        };

        for (const el of inputs) {
            const name = el.getAttribute('name') || '';
            const group = getGroupFromName(name);
            const idx = getValueIndexFromName(name);
            const property = norm(el.dataset.cafTagProperty);
            const value = norm(el.value);

            if (group && property && !propertyToGroup.has(property)) {
                propertyToGroup.set(property, group);
            }
            if (property && value && idx) {
                propValToIndex.set(`${property}|${value}`, idx);
            }
        }

        // 2) Parse current query into entries we can rewrite
        // We will collect and then replace relevant keys.
        const originalParams = Array.from(u.searchParams.entries());

        // Identify all group keys present in the URL, capture their current property values,
        // then compute the "correct" group from the DOM.
        // Example keys:
        //   "{g}_group.propertyvalues.property"
        //   "{g}_group.propertyvalues.operation"
        //   "{g}_group.propertyvalues.{i}_values"
        const groupKeyRe = /^(\d+)_group\.propertyvalues(?:\.(\d+)_values|\.property|\.operation)$/;

        // For stable rewrite, first collect per oldGroup the decoded property string (if present)
        const oldGroupToProperty = new Map();
        for (const [key, val] of originalParams) {
            const m = groupKeyRe.exec(key);
            if (!m) continue;
            const oldGroup = m[1];
            if (key.endsWith('.property')) {
                // value is URI-encoded path like ".%2Fjcr%3Acontent%2Fmetadata%2Fcaf%3Aip-family"
                const propDecoded = norm(val);
                oldGroupToProperty.set(oldGroup, propDecoded);
            }
        }

        // Build a new URLSearchParams and rewrite keys along the way
        const newParams = new URLSearchParams();

        for (const [key, val] of originalParams) {
            const m = groupKeyRe.exec(key);
            if (!m) {
                // Not a group.propertyvalues param, copy as-is
                newParams.append(key, val);
                continue;
            }

            const oldGroup = m[1];
            const oldIndex = m[2] || null;
            const propertyNorm = oldGroupToProperty.get(oldGroup) || '';

            // Determine the correct group from DOM for this property
            const correctGroup = propertyToGroup.get(propertyNorm);

            // If we cannot find this property in DOM, leave the param unchanged
            const targetGroup = correctGroup || oldGroup;

            // If this is a ".property" key, just rewrite group
            if (key.endsWith('.property')) {
                newParams.append(`${targetGroup}_group.propertyvalues.property`, val);
                continue;
            }

            // If this is an ".operation" key, just rewrite group
            if (key.endsWith('.operation')) {
                newParams.append(`${targetGroup}_group.propertyvalues.operation`, val);
                continue;
            }

            // It is a "{index}_values" key
            // We need to decode value to match DOM and find the correct index
            if (oldIndex != null) {
                // Value is something like "caf-tags%3Aip-family%2Fminions"
                const valueNorm = norm(val);

                // Look up the correct index using (property, value)
                const combinedKey = `${propertyNorm}|${valueNorm}`;
                const correctIndex = propValToIndex.get(combinedKey);

                const targetIndex = correctIndex || oldIndex;

                newParams.append(`${targetGroup}_group.propertyvalues.${targetIndex}_values`, val);
                continue;
            }

            // Fallback (should not hit)
            newParams.append(key, val);
        }

        // 3) Return the updated URL (preserve path and hash)
        return u.pathname + '?' + newParams.toString() + (u.hash || '');
    }

    (function populateSearchFromQuery() {
        const params = new URLSearchParams(window.location.search);
        const userPrompt = params.get("userPrompt");
        if (userPrompt && userPrompt.trim() !== "") {
            $(textbox).val(decodeURIComponent(userPrompt));
        }
    })();
});