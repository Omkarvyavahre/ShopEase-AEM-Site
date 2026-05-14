
jQuery((function ($, ns, messages, cart, semanticModal, licenseModal) {
    "use strict";

    var ADD_TO_CART = "add-to-cart",
        REMOVE_FROM_CART = "remove-from-cart",

        MESSAGE_CART_ADD = "cart-add",
        MESSAGE_CART_REMOVE = "cart-remove",
        MESSAGE_CART_EXISTS = "cart-exists",
        MESSAGE_CART_FULL_BYTES = "cart-full-bytes",
        MESSAGE_CART_FULL_FILES = "cart-full-files";

    /** Add to Cart **/

    $("body").off("click", ns.Elements.selector(ADD_TO_CART)).on("click", ns.Elements.selector(ADD_TO_CART), async function (e) {
        var assetPath = ns.Data.attr(this, "asset"),
            license = ns.Data.attr(this, "license"),
            modal;

        e.preventDefault();
        e.stopPropagation();

        if (cart.contains(assetPath)) {
            messages.show(MESSAGE_CART_EXISTS);
            return false;
        }

        const assetPaths = cart.paths();
        assetPaths.push(assetPath);
        
        // get total bytes that would result from adding this asset to the cart
        const metadata = await getAssetsMetadataByPaths(assetPaths, 'cart');
        let totalBytes = metadata.totalFileSize;

        if (totalBytes > getMaxBytesForCartDownload()) {
            messages.show(MESSAGE_CART_FULL_BYTES);
            return false;
        }

        if (license) {
            modal = licenseModal.modal(assetPath);
            modal.options.onApprove = function () {
                cart.add(assetPath);
                messages.show(MESSAGE_CART_ADD);
                return true;
            };
            semanticModal.show(modal);
        } else {
            cart.add(assetPath);
            messages.show(MESSAGE_CART_ADD);
            return true;
        }
    });


    /** Toggle Add/Remove Buttons for Cart **/

    function toggleCartButtons(addOperation, paths) {
        var showState = REMOVE_FROM_CART,
            hideState = ADD_TO_CART,
            assetSelector = '[data-asset-share-asset="' + paths + '"]',
            showSelector,
            hideSelector;

        // Is a Remove from Cart operation (aka Not an Add to Cart Operation)
        if (!addOperation) {
            showState = ADD_TO_CART;
            hideState = REMOVE_FROM_CART;
        }

        showSelector = assetSelector + ns.Elements.selector(showState);
        hideSelector = assetSelector + ns.Elements.selector(hideState);

        $(hideSelector).addClass("hidden").hide();
        $(showSelector).removeClass("hidden").show();
    }

    function flipAction(assetPath) {
        if (cart.contains(assetPath)) {
            toggleCartButtons(true, assetPath);
        } else {
            toggleCartButtons(false, assetPath);
        }
    }

    function handleCartButtonsUpdate() {
        var assetPath;
        ns.Elements.element(ADD_TO_CART).each(function() {
            assetPath = ns.Data.attr(this, "asset");
            flipAction(assetPath);
        });
    }

    $("body").on(ns.Events.SEARCH_END, function() {
        handleCartButtonsUpdate();
    });

    $("body").on(ns.Events.CART_CLEAR, function() {
        handleCartButtonsUpdate();
    });

    $("body").off(ns.Events.CART_ADD).on(ns.Events.CART_ADD, function(event, size, paths) {
        //messages.show(MESSAGE_CART_ADD);

        toggleCartButtons(true, paths);
    });

    // Handle DOM Ready AKA Page Load
    // Add Event Listener for when profile loaded to init
    $("body").on(ns.Events.PROFILE_LOAD, function() {
        handleCartButtonsUpdate();
    });

}(jQuery,
    AssetShare,
    AssetShare.Messages,
    AssetShare.Cart,
    AssetShare.SemanticUI.Modal,
    AssetShare.SemanticUI.Modals.LicenseModal)));