$(document).ready(function() {

    function setDownloadsButtonClicksForDLEs() {
        $('.download-link').click(function() {
            invokeDownloadsPageDownloadDLE($(this));
        });
    }

    function invokeDownloadsPageDownloadDLE(btn) {

        // get assetPaths to get metadata for
        let assetPaths = [];
        const singleFile = $(btn).data('asset-share-asset');
        if (singleFile) {
            assetPaths.push(singleFile);
        }
        else {
            assetPaths = scrapeAssetPathsFromPage($(btn));
        }

        const metadata = getAssetDetailsFromPage(assetPaths, $(btn));

        if (metadata.files.length === 1) {
            adobeDataLayer.push({
                event: 'fileDownload',
                download: metadata.files[0],
                location: getLocationForAnalytics($('body'))
            });
        }
        else if (metadata.files.length > 1) {
            adobeDataLayer.push({
                event: 'bulkFileDownload',
                files: metadata.files,
                location: getLocationForAnalytics($('body')),
                itemCount: metadata.files.length,
                totalFileSize: metadata.totalFileSize
            });
        }
    }

    function scrapeAssetPathsFromPage(btn) {
        let assetPaths = [];
        $(btn).closest('tr').find('.download-details-link').each(function() {
            const detailsLink = $(this).attr('href');
            if (detailsLink) {
                const assetPath = '/content/dam/' + detailsLink.split('/content/dam/').pop();
                if (assetPath) {
                    assetPaths.push(assetPath);
                }
            }
        });

        return assetPaths;
    }

    function getAssetDetailsFromPage(assetPaths, btn) {

        let metadata = {};
        let files = [];

        // get metadata for each assetPath from hidden html in the row
        $.each(assetPaths, function(index, value) {
            let mdata = {
                assetPath: value
            };

            $.each($(btn).closest('tr').find($('.caf-metadata-asset-values[data-asset-path="' + value + '"]')), function(index2, value2) {
                const key = $(this).attr('data-metadata-key');
                if (key) {
                    const val = $(this).text()?.trim() ?? undefined;

                    if (!val) {
                        mdata[key] = undefined;
                    }
                    else {
                        if (val[0] === "[") {
                            // handle as an array
                            mdata[key] = JSON.parse(val);
                        }
                        else if (key === 'fileSize') {
                            mdata[key] = parseInt(val);
                        }
                        else {
                            // handle as-is
                            mdata[key] = val;
                        }
                    }
                }
            });

            if (mdata) {
                files.push(mdata);
            }

        });

        metadata.files = files;

        // sum up the total fileSize
        metadata.totalFileSize = files.reduce((sum, item) => sum + item.fileSize, 0);

        return metadata;
    }

    setDownloadsButtonClicksForDLEs();

});
