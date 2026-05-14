$(document).ready(function() {

    function setDetailsPageClicksForDLEs() {
        $('[data-asset-share-id="download-asset-caf"]').click(function() {
            invokeDetailsPageDLE('fileDownload');
        });

        $('[data-asset-share-id="add-to-cart"]').click(function() {
            invokeDetailsPageDLE('addToCart');
        });

        $('[data-asset-share-id="remove-from-cart"]').click(function() {
            invokeDetailsPageDLE('removeFromCart');
        });

        // share is attached via the share modal
    }

    async function invokeDetailsPageDLE(action) {
        const assetPaths = [];
        assetPaths.push('/content/dam/' + window.location.href.split('/content/dam/').pop());

        const metadata = await getAssetsMetadataByPaths(assetPaths);

        let dleObject = {
            event: action,
            file: metadata.files[0],
            location: getLocationForAnalytics($('body'))
        };

        switch (action) {
            case 'fileDownload':
                dleObject.download = metadata.files[0];
                break;
            case 'add-to-cart':
            case 'remove-from-cart':
                dleObject.cart = metadata.files[0];
                break;
            default:
                break;
        }

        adobeDataLayer.push(dleObject);
    }

    setDetailsPageClicksForDLEs();

});
