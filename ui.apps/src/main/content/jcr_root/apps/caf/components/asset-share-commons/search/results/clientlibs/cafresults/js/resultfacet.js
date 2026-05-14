(function(history){
    var pushState = history.pushState;
    history.pushState = function(state) {
        if (typeof history.onpushstate == "function") {
            history.onpushstate({state: state});
        }

        return pushState.apply(history, arguments);
    };
})(window.history);


function updateFacets() {

    /* CAF CUSTOM: add facet counts */

    const facetsEle = document.getElementById("facet-counts");

    if (typeof (facetsEle) != 'undefined' && facetsEle != null) {

        const json = facetsEle.innerHTML;

        /* json example:
            <div id="facet-counts" class="hidden">
                [
                    {"tagid":"caf:studio|caf-tags:studio/dreamworks","count":10}
                    ,{"tagid":"caf:studio|caf-tags:studio/illumination","count":20}
                ]
            </div>
        */


        // get the total assets, to know if no assets were returned
        let totalAssets = "0";
        const totalCountEl = document.querySelector('.results-total-count');
        if (totalCountEl) {
            totalAssets = totalCountEl.innerHTML.trim();
        }
        /*const statistics = document.querySelectorAll('div.statistic');
        [].forEach.call(statistics, function (statistic) {
            totalAssets = statistic.querySelectorAll('div.value')[0].innerHTML.trim();
        });*/

        var otherSections = document.querySelectorAll('div.caf-facet-group-other');
        [].forEach.call(otherSections, function (otherSection) {
            if (totalAssets === "0") {
                otherSection.classList.add("hidden");

            } else {
                otherSection.classList.remove("hidden");

            }
        });

        // gather all the tags / properties sections
        const tagPropertyParentDivs = document.querySelectorAll('div.caf-facet-group-parent');

        // gather tags from search results
        const facetsJson = JSON.parse(json);

        // loop through all the tags in the tag selection components on the page
        [].forEach.call(tagPropertyParentDivs, function (tagPropertyParentDiv) {

            const tagPropertyDiv = tagPropertyParentDiv.querySelectorAll('div.caf-facet-group')[0];

            if (tagPropertyDiv !== undefined) {

                if (totalAssets === "0") {
                    // when in this block, no results were found in the search query. Hide all tag /property sections
                    tagPropertyDiv.classList.add("hidden");

                } else if (facetsJson.length <= 1) {
                    tagPropertyDiv.classList.remove("hidden");

                } else {

                    let anyInGroup = false;
                    const tagsFromComponent = tagPropertyDiv.querySelectorAll('div.caf-facet');
                    const constDcFormat = "dc:format";

                    const tagPropertyName = tagPropertyParentDiv.getElementsByTagName('INPUT')[0].value.replaceAll("./jcr:content/metadata/", "").replaceAll("./jcr:content/", "");

                    [].forEach.call(tagsFromComponent, function (tagFromComponent) {

                        let starting = true;

                        const inputNode = tagFromComponent.getElementsByTagName('INPUT')[0];
                        const labelNode = tagFromComponent.getElementsByTagName('LABEL')[0];

                        const tagIdFromComponent = inputNode.value;

                        // iterate through the facet counts json looking for exact matches, for tags
                        let k;
                        let found = false;
                        for (k = 0; k < facetsJson.length; ++k) {

                            const count = facetsJson[k].count;
                            if (count !== undefined) {

                                const jsonTagIdKeys = facetsJson[k].tagid.split("|");
                                const jsonPropertyName = jsonTagIdKeys[0];
                                const jsonTagId = jsonTagIdKeys[1];

                                /* specifically for aggregated dc:format file types, sum up values because file types like "Images" on the page aggregate several
                                /* image mime types, like image/tiff and image/jpeg */
                                /*if (constDcFormat === tagPropertyName
                                    && jsonPropertyName === tagPropertyName
                                    && tagIdFromComponent.indexOf(jsonTagId) !== -1) {

                                    found = true;
                                    anyInGroup = true;

                                    starting = aggregateFacetValues(labelNode, count, starting);
                                }


                                // assume remaining are direct tag values with no aggregation
                                else */
                                if (tagIdFromComponent === jsonTagId) {
                                    found = true;
                                    anyInGroup = true;
                                    if (labelNode.innerHTML.indexOf(")") === -1) {
                                        labelNode.innerHTML += ' <span class="caf-facet-value">(' + count.toLocaleString() + ')</span>';
                                    }

                                    if (constDcFormat === tagPropertyName) {
                                        // forcefully check file typ properties, as they are not being checked automatically after selecting a file type
                                        if (decodeURIComponent(window.location.href).replace(/\+/g, '%20').indexOf(jsonTagId) === -1) {
                                            inputNode.checked = null;
                                        }
                                        else {
                                            inputNode.checked = "checked";
                                        }
                                    }

                                    break;
                                }
                            }
                        }

                        if (found) {
                            inputNode.parentElement.classList.remove("hidden");
                        }
                        else {
                            inputNode.parentElement.classList.add("hidden");
                        }
                    });

                    if (anyInGroup) {
                        tagPropertyDiv.classList.remove("hidden");
                    } else {
                        tagPropertyDiv.classList.add("hidden");
                    }

                }
            }
        });
    }
}

function aggregateFacetValues(labelNode, count, starting) {

    if (labelNode.innerHTML.indexOf(")") === -1) {
        labelNode.innerHTML += ' <span class="caf-facet-value">(' + count.toLocaleString() + ')</span>';
    } else {
        const start = labelNode.innerHTML.indexOf('(');
        const stop = labelNode.innerHTML.indexOf(')');
        if (starting) {
            labelNode.innerHTML = labelNode.innerHTML.substring(0, start + 1) + count.toLocaleString() + ')';
            starting = false;
        } else {
            const currentCount = Number(labelNode.innerHTML.substring(start + 1, stop).replace(/[^\d.-]+/g, ''));
            labelNode.innerHTML = labelNode.innerHTML.substring(0, start + 1) + (currentCount + count).toLocaleString() + ')';
        }
    }

    return starting;
}

$(document).ready(function() {

    window.onpopstate = history.onpushstate = function(e) { updateFacets(); }

    updateFacets();

});
