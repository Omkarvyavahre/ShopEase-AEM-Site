// collection download button registration and ultimate actions in
// central clientlib-caf-download-utils/download-modal.js

$(document).ready(function() {

    function enforceLimitsForDownload_collection() {
        const collectionsDownloadButtonSelector = '.caf-collection-download-button';

        $(collectionsDownloadButtonSelector).each(function () {
            const filesCount = $(this).data('asset-share-count');
            const totalBytes = $(this).data('asset-share-totalbytes');

            enableDisableDownloadButton(
                '[data-asset-share-collection-id="' +
                $(this).data('asset-share-collection-id') + '"]' + collectionsDownloadButtonSelector,
                filesCount,
                totalBytes,
                getMaxBytesForCollectionDownload(),
                false);
        });
    }

    enforceLimitsForDownload_collection();

});
