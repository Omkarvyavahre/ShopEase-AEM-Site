async function invokeAddToCollectionsDLE(action, assetPaths, success) {
    let eventName = null;
    const location = getLocationForAnalytics($('body'));

    if (assetPaths.length === 1) {
        switch (action) {
            case 'add-to-usercollection':
                eventName = 'addToCollection'
                break;
            default:
                break;
        }
    }
    else if (assetPaths.length > 1) {
        switch (action) {
            case 'add-to-usercollection':
                eventName = 'bulkAddToCollection'
                break;
            default:
                break;
        }
    }

    const metadata = await getAssetsMetadataByPaths(assetPaths);

    if (metadata && eventName) {

        // single
        if (metadata.files.length === 1) {
            // single item event
            adobeDataLayer.push({
                event: eventName,
                collection: metadata.files[0],
                success: success,
                location: location
            });
        }

        // multi
        else if (metadata.files.length > 1) {
            // multi item event
            adobeDataLayer.push({
                event: eventName,
                files: metadata.files,
                count: assetPaths.length,
                success: success,
                location: location
            });
        }
    }
}

async function invokeRemoveFromOrDeleteCollection(assetPaths, action, success) {

    if (assetPaths) {
        const metadata = await getAssetsMetadataByPaths(assetPaths, 'collection');

        if (metadata && metadata.files) {

            if  (metadata.files.length === 1) {

                if (action === 'remove-from-usercollection') {
                    action = 'removeFromCollection';
                }
                else if (action === 'delete-usercollection') {
                    action = 'deleteCollectionWithSingleFile';
                }

                adobeDataLayer.push({
                    event: action,
                    collection: metadata.files[0],
                    location: getLocationForAnalytics($('body')),
                    success: success
                });
            }
            else if (metadata.files.length > 1) {

                if (action === 'remove-from-usercollection') {
                    action = 'bulkRemoveFromCollection';
                }
                else if (action === 'delete-usercollection') {
                    action = 'deleteCollectionWithMultipleFiles';
                }

                adobeDataLayer.push({
                    event: action,
                    files: metadata.files,
                    location: getLocationForAnalytics($('body')),
                    success: success
                });
            }
        }
    }
}
