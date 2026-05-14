// this is a duplicate js file from asset-share-commons/components/structure/user-menu
// this version adds $(document).ready to ensure that the badge is updated

jQuery((function($, ns, cart) {

    $(document).ready(function() {
        "use strict";

        function updateCartCountBadge(size) {
            ns.Elements.element("cart-count").text(size);
        }

        // On cart change
        $("body").on(ns.Events.CART_UPDATE, function(e, size, paths) {
            updateCartCountBadge(size);
        });

        // Page init
        function init() {
            updateCartCountBadge(cart.size);
        }

        // Add Event Listener for when profile loaded to init
        $("body").on(ns.Events.PROFILE_LOAD, function(e) {
            init();
        });

        /* in the unlikely event that the local profile has already loaded
           before our event listener has been registered */
        if(cart.isReady()) {
            init();
        }
    });

}(jQuery,
    AssetShare,
    AssetShare.Cart)));