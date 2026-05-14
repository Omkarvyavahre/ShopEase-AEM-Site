$(document).ready(function () {
    function updateHiddenLabel($select) {
        var selectedText = $select.find('option:selected').text()?.trim();
        var fieldName = $select.attr('name') + '_label';
        var $hiddenInput = $('input[name="' + fieldName + '"]');
        if ($hiddenInput.length) {
            $hiddenInput.val(selectedText);
        }
    }

    // Initialize on page load
    $('.cmp-form-options__select').each(function () {
        updateHiddenLabel($(this));
    });

    // Update when user changes selection
    $(document).on('change', '.cmp-form-options__select', function () {
        updateHiddenLabel($(this));
    });
});
