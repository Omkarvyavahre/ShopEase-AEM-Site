
jQuery((function ($, ns, messages, cart, semanticModal, licenseModal) {
    "use strict";

    var ADD_TO_CART = "caf-bulk-add-to-cart",
        MESSAGE_CART_ADD = "cart-add",
        MESSAGE_CART_EXISTS = "cart-exists",
        MESSAGE_CART_FULL_BYTES = "cart-full-bytes",
        MESSAGE_CART_FULL_FILES = "cart-full-files";

    let anyAdded = false;

    /** Add to Cart **/
    $("body").on("click", ns.Elements.selector(ADD_TO_CART), async function (e) {

        anyAdded = false;

        let assetPaths = cart.paths();

        $('.caf-cbx:checked').each(function () {

            const article = $(this).closest('article');

            var assetPath = ns.Data.attr(article, "asset")

            if (!cart.contains(assetPath)) {
                assetPaths.push(assetPath);
            }
        });

        // get total bytes that would result from adding this asset to the cart
        const metadata = await getAssetsMetadataByPaths(assetPaths, 'cart');
        let totalBytes = metadata.totalFileSize;

        if (totalBytes > getMaxBytesForCartDownload()) {
            messages.show(MESSAGE_CART_FULL_BYTES);
            return;
        }

        $('.caf-cbx:checked').each(function () {

            const article = $(this).closest('article');

            var assetPath = ns.Data.attr(article, "asset"),
                license = ns.Data.attr(article, "license"),
                modal;

            e.preventDefault();
            e.stopPropagation();

            if (!cart.contains(assetPath)) {
                if (license) {
                    modal = licenseModal.modal(assetPath);
                    modal.options.onApprove = function () {
                        cart.add(assetPath);
                        return true;
                    };
                    semanticModal.show(modal);
                } else {
                    cart.add(assetPath);
                    anyAdded = true;
                }
            }
        });

        if (anyAdded) {
            messages.show(MESSAGE_CART_ADD);
        }
        else {
            messages.show(MESSAGE_CART_EXISTS);
        }
    });


}(jQuery,
    AssetShare,
    AssetShare.Messages,
    AssetShare.Cart,
    AssetShare.SemanticUI.Modal,
    AssetShare.SemanticUI.Modals.LicenseModal)));