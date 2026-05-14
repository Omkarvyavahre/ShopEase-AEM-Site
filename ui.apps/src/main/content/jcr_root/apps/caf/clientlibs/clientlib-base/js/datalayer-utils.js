let cachedTagsCheckboxMap = null;

$(document).ready(function() {
// console logging data layer events
    if (window.adobeDataLayer) {
        setDebug();

        setGlobals();
    }

    function setDebug() {
        if ($('.adobeDataLayer-debug').text()?.trim()?.toLowerCase() === 'true') {
            // Wrap the original push method
            const originalPush = window.adobeDataLayer.push;

            // Override push to log data and call the original method
            window.adobeDataLayer.push = function (...args) {
                console.log("Adobe Data Layer Push:", ...args);
                return originalPush.apply(this, args); // Call the original push
            };

            console.log("Adobe Data Layer monitoring initialized.");
        }
    }

    function setGlobals() {

        const u = $('#datalayer-base').data('datalayer-adleu') || null;
        if (u) {

            // set global data to be included in every event push
            const injectedData = {
                globalData: {
                    u: u
                }
            };

            // Wrap the original push method
            const originalPush = window.adobeDataLayer.push;

            // Override the push method
            window.adobeDataLayer.push = function (...args) {
                // Inject the additional data
                // Check if the first argument is an object and merge the injected data
                if (args.length > 0 && typeof args[0] === "object" && !Array.isArray(args[0])) {
                    args[0] = { ...args[0], ...injectedData };
                } else {
                    // If the first argument is not an object, prepend the injected data
                    args.unshift(injectedData);
                }

                // Call the original push method with modified arguments
                return originalPush.apply(this, args);
            };
        }
    }
});

// create a map of tag values from the tags components on the page
async function getTagValuesMap() {

    if (cachedTagsCheckboxMap) {
        return cachedTagsCheckboxMap;
    }

    cachedTagsCheckboxMap = {};

    // Create a map of checkbox values to labels
    const response = await fetch("/conf/caf/services/get-caf-tags", {
        method: "GET"
    });
    const responseJson = await response.json();

    if (responseJson) {
        cachedTagsCheckboxMap = responseJson;
    }

    return cachedTagsCheckboxMap;
}

function getFileNameFromCard(article) {

    return $(article).find('[data-asset-share-id="download-asset-caf"]')?.data('asset-share-asset')?.trim()?.split('/')?.pop() ?? undefined;
}

function getFileSizeFromCard(article) {
    return parseFileSize($(article).find('.caf-size')?.text()?.trim()) ?? undefined;
}

function getFileTypeFromCard(article) {
    return $(article).find('.caf-file-type-rollup')?.text()?.trim() ?? undefined;
}

// get the asset category and asset type labels for a specific asset's card in results pages
function scrapeMetadataLabelsFromCard(article, tagsCheckboxMap) {

    let mdata = {};
    // Get metadata using cached $article reference
    mdata = getTagValueLabelsFromCard('studio', $(article), tagsCheckboxMap, mdata);
    mdata = getTagValueLabelsFromCard('ipFamily', $(article), tagsCheckboxMap, mdata);
    mdata = getTagValueLabelsFromCard('property', $(article), tagsCheckboxMap, mdata);
    mdata = getTagValueLabelsFromCard('assetCategory', $(article), tagsCheckboxMap, mdata);
    mdata = getTagValueLabelsFromCard('assetType', $(article), tagsCheckboxMap, mdata);

    mdata['fileName'] = getFileNameFromCard(article);
    mdata['fileType'] = getFileTypeFromCard(article);
    mdata['fileSize'] = getFileSizeFromCard(article);

    return mdata;
}

function getTagValueLabelsFromCard(fieldName, article, tagsCheckboxMap, mdata) {

    const id = $(article).find('.caf-' + fieldName).text().trim() || null;

    // may have multiple, comma-delimited tag ids
    const delim = ',';

    // check for and apply undefined value
    if (!id || typeof id !== "string") {
        const val = id ? tagsCheckboxMap[id] || undefined : undefined;
        mdata[fieldName] = val;
    }

    else { // add as an array
        let arrayVal = [];
        $.each(id.split(delim), function(index, loop_value) {
            const _idval = loop_value.trim();
            if (_idval !== '') {
                const val = _idval ? tagsCheckboxMap[_idval] || undefined : undefined;
                if (val) {
                    arrayVal.push(val);
                }
            }
        });

        mdata[fieldName] = arrayVal;
    }

    return mdata;
}

function getLocationForAnalytics(el) {

    if (isFromHomePage()) {
        return 'home page';
    }

    if (window.location.href.indexOf('/search.html') !== -1) {
        return 'search page';
    }

    if (window.location.href.indexOf('/collections.html') !== -1) {
        return 'collections page';
    }

    if (window.location.href.indexOf('/collectiondetails.html') !== -1) {
        return 'collection details page';
    }

    if (window.location.href.indexOf('/downloads.html') !== -1) {
        return 'downloads page';
    }

    if (window.location.href.indexOf('/details.html') !== -1
        || window.location.href.indexOf('/details/') !== -1) {
        return 'details page';
    }

    if ($(el).closest('[data-asset-share-id="cart-modal"]').length) {
        return 'cart modal';
    }

    return window.location.href.split('/').pop().replaceAll('.html', ' page');
}

async function getAssetsMetadataByPaths(assetPaths, location_type) {
    const METADATA_URL = '/conf/caf/services/get-assets-metadata';

    // get metadata for the DLE
    let metadata = 0;
    await $.ajax({
        type: 'POST',
        url: METADATA_URL,
        contentType: 'application/json',
        dataType: 'json',
        data: JSON.stringify({
            assetPaths: assetPaths
        }),
        cache: false,
        success: function (response) {
            metadata = response;
        },
        error: function () {
        }
    });

    if (metadata && metadata.files) {

        // normalize
        metadata = replaceEmptyValuesWithUndefined(metadata);

        if (location_type === 'cart') {
            metadata.cart = true;
        }
    }

    return metadata;
}

async function invokeCollectionsOrCartDownloadAllDLE(assetPaths, location_type) {

    const metadata = await getAssetsMetadataByPaths(assetPaths, location_type);

    if (metadata && metadata.files) {
        invokeBulkDownloadDLE(metadata);
    }
}

function invokeBulkDownloadDLE(data) {
    if (!data.location) {
        data.location = getLocationForAnalytics($('body'));
    }

    // Push the downloads data to the data layer
    let dleObject = null;
    if (data.files.length === 1) {
        dleObject = {
            event: 'fileDownload',
            download: data.files[0],
            location: data.location
        };
    }
    else if (data.files.length > 1) {
        dleObject = {
            event: 'bulkFileDownload',
            files: data.files,
            location: data.location,
            totalFileSize: data.totalFileSize,
            itemCount: data.files.length
        };
    }

    if (dleObject) {

        // add cart attribute if this request came from cart
        if (data.cart) {
            dleObject.cart = true;
        }

        // push event
        adobeDataLayer.push(dleObject);

    }
}

function replaceEmptyValuesWithUndefined(obj) {
    for (const key in obj) {
        if (obj.hasOwnProperty(key)) {
            if (obj[key] === "" || obj[key] === null) {
                obj[key] = undefined; // Replace empty values with undefined
            } else if (Array.isArray(obj[key])) {
                // Handle arrays by iterating through their elements
                obj[key] = obj[key].map(item =>
                    (item === "" || item === null)
                        ? undefined
                        : (typeof item === "object" && item !== null)
                            ? replaceEmptyValuesWithUndefined(item)
                            : item
                );
            } else if (typeof obj[key] === "object" && obj[key] !== null) {
                // Recursively handle nested objects
                replaceEmptyValuesWithUndefined(obj[key]);
            }
        }
    }
    return obj;
}

// fire on scroll, after a short pause
$(document).ready(function () {
    let scrollTimeout;

    $('body').scroll(function () { // Using body as scrollable container

        // Clear any existing timeout
        clearTimeout(scrollTimeout);

        // Set a timeout to fire after scrolling stops
        scrollTimeout = setTimeout(function () {

            const scrollTop = $('body').scrollTop(); // Get vertical scroll position
            const documentHeight = $(document).height(); // Total document height
            const windowHeight = $(window).height(); // Height of the viewport

            // Calculate scroll percentage
            const  exactScrollPercentage = Math.round((scrollTop / (documentHeight - windowHeight)) * 100);
            const scrollPercentage = Math.min(Math.ceil(exactScrollPercentage / 25) * 25, 100);

            // Push the scroll data
            adobeDataLayer.push({
                event: 'scrollDepth',
                scroll: {
                    percentage: scrollPercentage,
                    exactPercentage: exactScrollPercentage
                },
                location: getLocationForAnalytics($('body'))
            });

        }, 500); // Debounce delay
    });
});


// fire on a tag link clicks
$(document).ready(function() {
    $('body a').on('click', function(e) {

        const link = e.target;
        const href = $(link).attr('href') || undefined;
        const title = $(link).attr('title') || undefined;
        let text = $(link).text() || undefined;
        const target = $(link).attr('target') || undefined;

        if (text) {
            text = text.replaceAll('\\n', '').trim();
        }
        adobeDataLayer.push({
            event: 'CTALinkClick',
            linkClick: {
                link: href,
                linkText: text,
                linkTitle: title,
                linkTarget: target
            },
            location: getLocationForAnalytics($('body'))
        })
    });
});
