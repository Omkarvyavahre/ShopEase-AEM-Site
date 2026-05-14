// this is a duplicate js file from asset-share-commons/components/structure/user-menu
// this version adds $(document).ready to ensure that the user profile displays

jQuery((function($, ns, cart, store) {
    "use strict";

    $(document).ready(function() {

        var profile = store.getUserProfile(),
            ANONYMOUS_SECTION_ID = "cmp-user-menu__profile--anonymous",
            AUTHENTICATED_SECTION_ID = "cmp-user-menu__profile--authenticated",
            AUTHENTICATED_DISPLAY_NAME_ID = "cmp-user-menu__profile-display-name",
            AUTHENTICATED_PROFILE_PIC_ID = "cmp-user-menu__profile-pic--available",
            AUTHENTICATED_PROFILE_PIC_UNAVAILABLE_ID = "cmp-user-menu__profile-pic--unavailable";

        function isAnonymous() {
            var authorizableId = profile.authorizableId_xss;
            return !authorizableId || "anonymous" === authorizableId;
        }

        function showAnonymous() {
            var anonymousSection = ns.Elements.element(ANONYMOUS_SECTION_ID),
                authenticatedSection = ns.Elements.element(AUTHENTICATED_SECTION_ID);

            authenticatedSection.hide();
            anonymousSection.show();
        }

        function showAuthenticated() {
            var anonymousSection = ns.Elements.element(ANONYMOUS_SECTION_ID),
                authenticatedSection = ns.Elements.element(AUTHENTICATED_SECTION_ID),
                profilePicUnavailable = ns.Elements.element(AUTHENTICATED_PROFILE_PIC_UNAVAILABLE_ID);

            // Set display name
            authenticatedSection.find(ns.Elements.selector(AUTHENTICATED_DISPLAY_NAME_ID)).text(profile["name_xss"]);
            profilePicUnavailable.show();
            anonymousSection.hide();
            authenticatedSection.show();
        }

        function init() {
            profile = store.getUserProfile();
            if (isAnonymous()) {
                showAnonymous();
            } else {
                showAuthenticated();
            }
        }

        // Events
        $("body").on("click", ns.Elements.selector("cmp-user-menu__logout-link"), function() {
            cart.clear();
        });

        $("body").on(ns.Events.PROFILE_LOAD, function(e) {
            init();
        });

        $('.user-menu.my-downloads-link').on('click', function() {
            let phrases = [
                'Gathering downloads',
                'Checking statuses',
                'Please wait'
            ];

            showCAFLoader(phrases);
        });

        /* in the unlikely event that the local profile has already loaded
        before our event listener has been registered */
        if(store.isReady()) {
            init();
        }
    });
}(jQuery,
    AssetShare,
    AssetShare.Cart,
    AssetShare.Store.Profile)));

