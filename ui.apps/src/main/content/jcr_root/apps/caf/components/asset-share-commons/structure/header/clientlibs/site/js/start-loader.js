$(document).ready(function() {

    const HOME = 'Home',
        ANNOUNCEMENTS = 'Announcements',
        COLLECTIONS = 'Collections',
        COLLECTIONS_COOKIE = 'caf-coll';

    function checkCollectionsLink(currentTitle) {
        return !(currentTitle === COLLECTIONS && cookieExists(COLLECTIONS_COOKIE));
    }

    function startLoader(e) {
        const skippedItems = [
            HOME,
            ANNOUNCEMENTS,
            COLLECTIONS
        ];

        const currentTitle = $(e.target).data('asset-share-title');
        if ($.inArray(currentTitle, skippedItems) !== -1) {

            // don't show loader if on collections link and collections cookie exists
            if (checkCollectionsLink(currentTitle)) {

                let phrases = [
                    'Checking permissions',
                    'Gathering data',
                    'Please wait'
                ];

                showCAFLoader(phrases);
            }
        }
    }

    // register click event for menu items
    $('.cmp-mobile-menu__item, .cmp-menu__item').on('click', function(e) {
        startLoader(e);
    });

});