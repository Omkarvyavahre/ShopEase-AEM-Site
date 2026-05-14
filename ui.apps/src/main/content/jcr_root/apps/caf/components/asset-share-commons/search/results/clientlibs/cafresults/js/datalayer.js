function getPrimarySearchDataLayerValues() {
    const searchTerm = $('input[name="fulltext"]').val() || undefined;
    const resultsCount = $('.results-total-count').text() || undefined;
    const resultsHasMore = $('.results-total-count-hasmore').text() || null;

    const searchPaths = getSearchPathsFromUrl();
    const searchFilter = scrapeCheckedFilters(); // Get the searchFilter value
    const fromHomePageData = getAnalyticsValuesFromCookies_WhenFromHomePage();

    const dataLayerValues = {
        searchTerm: searchTerm,
        resultCount: isNaN(Number(resultsCount)) ? undefined : Number(resultsCount),
        hasMoreResults: resultsHasMore !== null
    };

    // Add search paths only if it is not null
    if (searchPaths !== null) {
        dataLayerValues.searchPaths = searchPaths;
    }

    // Add searchFilter only if it is not null
    if (searchFilter !== null) {
        dataLayerValues.searchFilter = searchFilter;
    }

    // Add data related to home page tile clicks
    if (fromHomePageData !== null) {
        dataLayerValues.homepageClickData = fromHomePageData;
    }

    return dataLayerValues;
}

function invokeSearchInitiationAfterGettingSearchResultsDLE() {
    // this runs after search results are retrieved
    $(document).ready(function () {

        const location = getLocationForAnalytics($('body'));

        if (location === 'search page' || location === 'collection details page') {
            const data = getPrimarySearchDataLayerValues();

            // check for tags cookie
            const clickedTagJson = getTagsValueFromCookieAndDelete();
            if (clickedTagJson) {

                data.searchFilter = clickedTagJson;

                // searchFilterInteraction event
                adobeDataLayer.push({
                    event: "searchFilterInteraction",
                    search: data
                });
            } else if (location !== 'collection details page') {
                // searchInitiation event
                adobeDataLayer.push({
                    event: "searchInitiation",
                    search: data
                });
            }

            // noSearchResults event
            if (!data.resultCount) {
                adobeDataLayer.push({
                    event: "noSearchResults",
                    search: data
                });
            }
        }
    });
}

function getSearchPathsFromUrl() {

    // paths values originate from results component
    const queryString = window.location.search; // Get the query string part of the URL
    const urlParams = new URLSearchParams(queryString);
    const strSearchPaths = urlParams.get('paths'); // Retrieves 'paths' or null if it doesn't exist

    if (strSearchPaths !== null) {
        return strSearchPaths.split(',').map(function (item) {
            return $.trim(item); // Use $.trim() to remove leading/trailing spaces
        });
    }

    return null;
}

function getAnalyticsValuesFromCookies_WhenFromHomePage() {

    // a1 and a2 cookies originate from featured-tags component
    const from = getCookie('a1');
    const tileType = getCookie('a2')

    if (from) {
        deleteCookie('a1');
    }
    if (tileType) {
        deleteCookie('a2');
    }

    let json = {}

    if (from === 'home') {
        const tagName = $('.results-title-bar')?.text()?.trim() ?? null;

        json.tileType = tileType;
        json.tileTag = tagName;
    }

    return Object.keys(json).length === 0 ? null : json;
}

function getTagValueText(checkbox) {
    // Get the label text associated with the checkbox
    const label = checkbox.closest('.ui.checkbox.caf-facet').find('.tag-value-english');
    return label.text().trim();
}

function getTagSectionTitle(checkbox) {
    return checkbox
        .closest('.ui.fluid.styled.accordion.field')
        .find('.tag-title-english')
        .text()
        .trim();
}

function scrapeCheckedFilters() {
    const primaryParent = $('[data-asset-share-id="rail"]');

    // Find all checked checkboxes within the primary parent
    const checkedCheckboxes = primaryParent.find('input[type="checkbox"]:checked');

    let groupedData = {};

    checkedCheckboxes.each(function () {
        const checkbox = $(this);

        // Get the label text associated with the checkbox
        const labelText = getTagValueText(checkbox);

        // Find the closest preceding section title with the class "tag-title-english"
        const sectionText = getTagSectionTitle(checkbox);

        // Group the filters under their respective sections
        if (!groupedData[sectionText]) {
            groupedData[sectionText] = [];
        }
        groupedData[sectionText].push(labelText);
    });

    groupedData = normalizeJsonObjectFromArraysToStrings(groupedData);

    return Object.keys(groupedData).length > 0 ? groupedData : null;
}

function normalizeJsonObjectFromArraysToStrings(jsonObj) {
    for (const key in jsonObj) {
        if (jsonObj.hasOwnProperty(key)) {
            const value = jsonObj[key];
            // Check if the value is an array with exactly one element
            if (Array.isArray(value) && value.length === 1) {
                jsonObj[key] = value[0]; // Replace the array with the single value as a string
            }
        }
    }
    return jsonObj;
}

function setCardAndBulkClicksDLE() {

    $(document).ready(async function () {
        // do this outside of the click function
        const tagsCheckboxMap = await getTagValuesMap();

        // Handle bulk download click
        $('#caf-selectall-action-download').click(async function () {
            const metadata = await getSelectedResultsData($(this));
            invokeBulkDownloadDLE(metadata);
        });

        // Handle bulk add-to-cart clicks
        $('[data-asset-share-id="caf-bulk-add-to-cart"]').click(async function () {
            await invokeBulkCartActionDLE($(this), 'bulkAddToCart');
        });

        // Handle the click event on .cmp-image__wrapper--card elements
        $('.cmp-image__wrapper--card, ' +
            '.cmp_card__action-buttons .add-to-usercollection,' +
            '.cmp_card__action-buttons [data-asset-share-id="share-asset"], ' +
            '.cmp_card__action-buttons [data-asset-share-id="add-to-cart"], ' +
            '.cmp_card__action-buttons [data-asset-share-id="remove-from-cart"], ' +
            '.caf-card [data-asset-share-id="download-asset-caf"]')
            .click(function (e) {

                if (!isFromHomePage()) {

                    invokeSearchResultsCardClick(e.currentTarget, tagsCheckboxMap);

                }
            });
    });
}

function invokeSearchResultsCardClick(btn, tagsCheckboxMap) {
    const primarySearchData = getPrimarySearchDataLayerValues();

    const article = $(btn).closest('article');

    // Check if href is valid and extract asset path
    const assetPath = $(btn).attr('data-asset-share-asset') || undefined;

    // get metadata labels from tags on the page in separate component
    const metadata = getMetadataFromCard($(article), tagsCheckboxMap);

    let downloadData = {};

    let click_action = 'details'; // Default action

    // Define a mapping of selectors to actions
    const actionMap = {
        '.cmp_card__action-buttons .add-to-usercollection': 'add-to-collection',
        '.cmp_card__action-buttons [data-asset-share-id="share-asset"]': 'share',
        '.cmp_card__action-buttons [data-asset-share-id="add-to-cart"]': 'add-to-cart',
        '.cmp_card__action-buttons [data-asset-share-id="remove-from-cart"]': 'remove-from-cart',
        '.caf-card [data-asset-share-id="download-asset-caf"]': 'download'
    };

    // Iterate through the mapping to find the matching action
    for (const [selector, action] of Object.entries(actionMap)) {
        const match = $(btn).closest(selector);
        if (match.length) { // Check if a match was found
            click_action = action;
            break;
        }
    }

    const filename = assetPath.split('/').pop();

    if (click_action === 'download') {
        downloadData = getSingleDownloadDataFromCard($(article), assetPath, metadata);
    }

    // send add-to-cart / remove-from-cart event, when invoked from a result tile
    // collection adds are handled in the collections modal
    if (click_action === 'add-to-cart' || click_action === 'remove-from-cart') {

        click_action = click_action === 'add-to-cart' ? 'addToCart' : 'removeFromCart';

        adobeDataLayer.push({
            event: click_action,
            cart: {
                assetPath: assetPath,
                fileName: filename,
                ...metadata
            },
            location: getLocationForAnalytics($(article)),
        });
    }

    // Push the enriched data to the data layer
    adobeDataLayer.push({
        event: "searchResultClick",
        search: primarySearchData,
        file: {
            assetPath: assetPath,
            fileName: filename,
            ...metadata
        },
        action: click_action,
        location: getLocationForAnalytics($(article)),
    });

    // Push the download data, if exists
    if (Object.keys(downloadData).length !== 0) {
        adobeDataLayer.push(downloadData);
    }
}

function getMetadataFromCard(article, tagsCheckboxMap) {
    // get asset metadata labels from tags on the page in separate component
    return scrapeMetadataLabelsFromCard(
        $(article),
        tagsCheckboxMap);
}

function getSingleDownloadDataFromCard(article, assetPath, metadataFromCard) {
    // set downloadData
    const file = getSearchResultFileAnalyticsData($(article), assetPath, metadataFromCard);

    return {
        event: 'fileDownload',
        download: file,
        location: getLocationForAnalytics($(article))
    }
}

function getSearchResultFileAnalyticsData(article, assetPath, metadataFromCard) {
    return {
        assetPath: assetPath,
        ...metadataFromCard
    }
}

async function invokeBulkCartActionDLE(el, action) {
    const data = await getSelectedResultsData(el);

    // Push the cart data to the data layer
    if (data.files.length === 1) {
        if (action === 'bulkAddToCart') {
            action = 'addToCart';
        } else if (action === 'bulkRemoveFromCart') {
            action = 'removeFromCart';
        }

        adobeDataLayer.push({
            event: action,
            cart: data.files[0],
            location: data.location
        });
    } else if (data.files.length > 1) {
        adobeDataLayer.push({
            event: action,
            files: data.files,
            location: data.location,
            totalFileSize: data.totalFileSize,
            cartCount: data.files.length
        });
    }
}

async function getSelectedResultsData(el) {

    let files = [];

    const tagsCheckboxMap = await getTagValuesMap();

    $('.caf-cbx:checked').each(function () {
        const article = $(this).closest('article');
        const assetPath = $(this).attr('id')?.replace('cbx_', '') || undefined;
        const metadataFromCard = getMetadataFromCard($(article), tagsCheckboxMap);

        const file = getSearchResultFileAnalyticsData($(article), assetPath, metadataFromCard);
        files.push(file);
    });

    // sum up the total fileSize
    const totalFileSize = files.reduce((sum, item) => sum + item.fileSize, 0);

    return {
        files: files,
        location: getLocationForAnalytics($(el)),
        totalFileSize: totalFileSize,
        itemCount: files.length
    };
}

$(document).ready(function () {
    setCardAndBulkClicksDLE();
    invokeSearchInitiationAfterGettingSearchResultsDLE();
});