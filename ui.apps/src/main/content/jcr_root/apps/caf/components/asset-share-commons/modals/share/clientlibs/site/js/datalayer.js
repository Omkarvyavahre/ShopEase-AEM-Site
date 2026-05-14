async function invokeAssetShareDLE(assetPaths, success) {

    const location = getLocationForAnalytics($('body'));

    const metadata = await getAssetsMetadataByPaths(assetPaths);

    // assetShare event
    if (metadata.files.length === 1) {
        adobeDataLayer.push({
            event: 'assetShare',
            share: metadata.files[0],
            location: location
        });
    }
    else if (metadata.files.length > 1) {
        adobeDataLayer.push({
            event: 'bulkAssetShare',
            files: metadata.files,
            success: success,
            assetCount: metadata.files.length,
            location: location,
            totalFileSize: metadata.totalFileSize
        });
    }
}