jQuery((function ($, ns) {
    "use strict";

    var resizeDebounce;

    function alignCards() {

        const params = new Proxy(new URLSearchParams(window.location.search), {
            get: (searchParams, prop) => searchParams.get(prop),
        });
        let tagValue = params.tag;
        const allowSpinnerClose = null === tagValue;

        $('.cmp-search-results .cmp-cards').has('.cmp-card').each(function () {

            setTimeout(function () {
                var cards = $(this),
                    minimumMargin = 20,
                    availableWidth = Math.floor(cards.innerWidth()),
                    cardWidth = $(cards.find('.cmp-card')[0]).outerWidth(),
                    cardAdjustedWidth = cardWidth + minimumMargin,
                    cardsPerRow = Math.floor(availableWidth / cardAdjustedWidth),
                    widthTakenByCards = cardsPerRow * cardAdjustedWidth,
                    widthAvailableForMargin = availableWidth - widthTakenByCards,
                    rightMargin = Math.floor(widthAvailableForMargin / cardsPerRow) + minimumMargin - 2

                cards.find('.cmp-card').css("margin-left", 0).css("margin-right", rightMargin);
                if (allowSpinnerClose) {
                    //hideCAFLoader();
                }
                if (typeof updateFacets === "function") {
                    updateFacets();
                }

                $('#resultant-cards').show();
            }, 0);
        });

        if ($('.cmp-search-results .cmp-cards').has('.cmp-card')) {
            if (allowSpinnerClose) {
                //hideCAFLoader();
            }
            if (typeof updateFacets === "function") {
                updateFacets();
            }
        }

        if (allowSpinnerClose) {
            $('#results-content').removeClass('hidden');
        }
        $('#resultant-cards').show();

    }

    function setCardHover() {
        // select checkboxes
        $('.caf-cbx').change(function(){
            const checked = $(this).prop('checked');
            indivSAChanged(checked, $(this).parent().parent());
        });

        // enable select-all hover states
        $('.caf-card').hover(
            function () {
                const lbl = $(this).find('.caf-select-cbx-border');
                $(lbl).show();
            },
            function () {
                const lbl = $(this).find('.caf-select-cbx-border');
                if (!$(lbl).hasClass('persist')) {
                    $(lbl).hide();
                }
            }
        );
    }

    function adjustFeatured() {
        const elFeatured = $('#resultant-featured-cards');
        const bulkActions = $('#collection-detail-statistics-bulk-actions')?.parent()?.parent();
        const existingClone = $('#collection-detail-statistics-bulk-actions-clone');

        // CASE 1: Featured results exist — ensure clone exists and hide the original
        if (elFeatured.length > 0 && bulkActions.length > 0) {
            if (existingClone.length === 0) {
                const clonedBulk = bulkActions.clone(true, true)
                    .addClass('caf-bulk-clone')
                    .attr('id', 'collection-detail-statistics-bulk-actions-clone')
                    .show();

                elFeatured.after(clonedBulk);
                console.debug('[adjustFeatured] cloned bulk actions under featured results.');
            }

            // hide the original while clone is showing
            bulkActions.hide();
        }

        // CASE 2: No featured results — remove clone and show original
        else if (elFeatured.length === 0) {
            if (existingClone.length > 0) {
                existingClone.remove();
                console.debug('[adjustFeatured] removed bulk actions clone (no featured results).');
            }

            // re-show the original
            bulkActions.show();
        }
    }

    // Align with debounce
    $(window).on("resize", function (e) {
        clearTimeout(resizeDebounce);
        resizeDebounce = setTimeout(alignCards, 250);
    });


    // Loader display when searches begin
    $("body").on(ns.Events.SEARCH_BEGIN, function (e, searchType) {

        if (searchType === 'search') { // alt is 'load-more'
            $('#resultant-cards').hide();
        }

        $('.caf-selectall-actions').hide();

        startResultsLoader();

        // Loader to hide when there are no results
        $("body").on(ns.Events.SEARCH_END, function () {
            if (typeof updateFacets === "function") { updateFacets(); }

            $('#results-content').removeClass('hidden');
            $('#resultant-cards').show();
            hideCAFLoader();
        });

    });

    // Align when searches end
    $("body").on(ns.Events.SEARCH_END, function () {
        setResultsBanner();
        setResultsTitleBar();
        adjustFeatured();
        alignCards();
        setCardHover();

        setCardAndBulkClicksDLE();

        odrAndInitializeAccordion()

        hideCAFLoader();
    });

    $(document).ready(function() {

        adjustFeatured();

        // Align on page load
        alignCards();

        setCardHover();
    });

}(jQuery,
    AssetShare)));
