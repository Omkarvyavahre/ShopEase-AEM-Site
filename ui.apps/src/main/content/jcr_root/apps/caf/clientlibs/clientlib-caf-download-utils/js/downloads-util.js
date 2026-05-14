function getMaxFilesForDownload() {
    return 50;
}

function getMaxBulkBytesForDownload() {
    const maxGB = 2;
    return maxGB * 1024 * 1024 * 1024; // in bytes
}

function getMaxBytesForCartDownload() {
    const maxGB = 10;
    return maxGB * 1024 * 1024 * 1024; // in bytes
}

function getMaxBytesForCollectionDownload() {
    const maxGB = 10;
    return maxGB * 1024 * 1024 * 1024; // in bytes
}

function getMaxFilesReachedDownloadMessage(maxFiles) {
    return Granite.I18n.get('Too many assets selected. Up to {0} assets can be downloaded at one time.', maxFiles);
}

function getMaxFileSizeReachedDownloadMessage(maxBytes) {
    return Granite.I18n.get('Download too large. Maximum download size for multiple files is {0}.', formatFileSize(maxBytes));
}

function getEmptyDownloadMessage() {
    return Granite.I18n.get('No active files found. Nothing to download.');
}

async function checkDownloads(requestedPathsArray, ns, AssetShare, downloadId = null, uInfo = null) {
    const prefix = getHostnamePrefix();
    let validPaths = [];

    const email = await getEmail();
    const profile = ns.Store.Profile.getUserProfile();
    const uname = profile.name;
    const uid = profile.authorizableId;

    let userJson = {};
    if (uInfo) {
        userJson = uInfo;
    }
    else {
        userJson = {
            email: email,
            name: uname,
            uid: uid
        };
    }

    let azureId = null;
    let stopDimmer = true; // do not stop only on successful AEM-only downloads with no watermarking

    // construct json string for paths
    let assetDownloadItems = [];
    requestedPathsArray.forEach(function(path) {
        assetDownloadItems.push({ "assetUrl": prefix + path });
    });

    await (async () => {

        const rawResponse = await fetch('/conf/caf/services/requestdownload', {
            method: 'POST',
            headers: {
                'Accept': 'application/json',
                'Content-Type': 'application/json'
            },
            body: JSON.stringify({
                id: downloadId,
                assetDownloadItems: assetDownloadItems,
                user: userJson
            })
        });

        await rawResponse;
        const json = await rawResponse.json();

        if (rawResponse.status === 401 || json.status === 401) {
            AssetShare.Messages.show('download-access-denied');
        } else if (rawResponse.status === 409 || json.status === 409) {
            AssetShare.Messages.show('download-exists');
        } else if (rawResponse.status === 206 || json.status === 206) {
            // access not allowed to some assets

            azureId = json.azureId;

            if (json.msg === "watermarkNotRequired") {
                // none require watermarking
                AssetShare.Messages.show('download-partial-access-denied-no-wm');
                formParent.append(form);

                // remove assets user cannot access, from form
                requestedPathsArray.forEach(function (path) {
                    let exists = false;
                    json.AssetUrls.forEach(function (au) {
                        if (au.AssetUrl.replaceAll(prefix, "") === path) {
                            exists = true;
                        }
                    });

                    if (exists) {
                        validPaths.add(path);
                    }
                });

                incrementDownloadsBadge(1);

                stopDimmer = validPaths.length === 1; // aem-only download, leave time for AEM to process zip, if multiple files
            } else {
                incrementDownloadsBadge(1);

                // some required watermarking
                AssetShare.Messages.show('download-partial-access-denied-wm');
            }
        } else if (rawResponse.status === 304 || json.status === 304) {
            incrementDownloadsBadge(1);

            azureId = json.azureId;
            validPaths = requestedPathsArray;
            stopDimmer = validPaths.length === 1; // aem-only download, leave time for AEM to process zip
        } else if (rawResponse.status !== 200 || json.status !== 200) {
            AssetShare.Messages.show('download-error');
        } else {
            // watermarked asset request submitted
            incrementDownloadsBadge(1);

            AssetShare.Messages.show('download-requested');
        }

    })();

    return { id: azureId, paths: validPaths, stopDimmer: stopDimmer };
}

function getHostnamePrefix() {
    const l = new URL(window.location);
    const prefix = l.protocol + '//'
        + l.hostname
        + (l.port !== '' && l.port !== '443' ? ':' + l.port : '');

    return prefix;
}

function formatFileSize(bytes) {
    if (isNaN(bytes) || bytes < 0) {
        return "0 B"; // Handle invalid or negative numbers
    }

    const units = ["Bytes", "KB", "MB", "GB", "TB", "PB"];
    const factor = 1024; // Conversion factor

    let i = 0; // Index to track the unit
    while (bytes >= factor && i < units.length - 1) {
        bytes /= factor;
        i++;
    }

    const decimalPlaces = (i >= 3) ? 1 : 0; // 1 decimal for GB or higher
    return `${bytes.toFixed(decimalPlaces)} ${units[i]}`;
}

function parseFileSize(sizeText) {
    const sizeUnits = sizeText.split(' ');
    let sizeValue = parseFloat(sizeUnits[0]);
    const unit = sizeUnits[1];

    switch (unit) {
        case 'B':
            return Math.round(sizeValue);
        case 'KB':
            return Math.round(sizeValue * 1024);
        case 'MB':
            return Math.round(sizeValue * 1024 * 1024);
        case 'GB':
            return Math.round(sizeValue * 1024 * 1024 * 1024);
        default:
            return 0;
    }
}

function enableDisableDownloadButton(downloadButtonSelector, filesCount, totalBytes, maxBytes, enforceMaxFiles) {
    const maxFiles = getMaxFilesForDownload();
    const messages = {
        maxFiles: getMaxFilesReachedDownloadMessage(maxFiles),
        maxSize: getMaxFileSizeReachedDownloadMessage(maxBytes),
        empty: getEmptyDownloadMessage(),
        default: Granite.I18n.get('Download')
    };
    const messageSuffix = ` (${formatFileSize(totalBytes)})`;

    $(downloadButtonSelector).each(function () {
        const downloadButton = $(this);
        let message = messages.default;
        let disableButton = false;

        if (enforceMaxFiles && filesCount > maxFiles) {
            message = `${messages.maxFiles}${messageSuffix}`;
            disableButton = true;
        } else if (totalBytes > maxBytes) {
            message = `${messages.maxSize}${messageSuffix}`;
            disableButton = true;
        } else if (totalBytes === 0) {
            message = messages.empty;
            disableButton = true;
        } else {
            message += messageSuffix;
        }

        disableButton ? disableCAFButton(downloadButton, message) : enableCAFButton(downloadButton, message);
    });
}

function disableCAFButton(button, message) {
    $(button).prop('disabled', true).attr('title', message);
}

function enableCAFButton(button, message) {
    $(button).prop('disabled', false).attr('title', message);
}

function incrementDownloadsBadge(increment) {
    increment = increment ? increment : 1;
    const el = $('[data-asset-share-id="downloads-count"]');

    if (el) {
        const currentCount = $(el).text();
        $(el).text(isNaN(Number(currentCount)) ? increment : Number(currentCount) + increment);
    }
}