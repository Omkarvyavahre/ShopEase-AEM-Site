
$(document).ready(function() {

    $(document).on('click', '.clear-date-range', function () {
        const $container = $(this).closest('.cmp-search-date-range');

        // Clear lowerBound and upperBound inputs inside the date range container
        $container.find('input[name$=".lowerBound"], input[name$=".upperBound"]').each(function () {
            $(this).val('');
        });

        $container.find('input[name$=".lowerBound"], input[name$=".upperBound"]').each(function () {
            $(this).trigger('change');
        });

    });

});