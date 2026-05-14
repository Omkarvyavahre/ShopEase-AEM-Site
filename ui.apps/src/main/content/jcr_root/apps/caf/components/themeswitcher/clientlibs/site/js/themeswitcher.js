const active_theme_button = 'active-theme-button';
const themeswitcher_id_light = 'themeswitcher-light';
const themeswitcher_id_dark = 'themeswitcher-dark';

$(document).ready(function() {

    $('#' + themeswitcher_id_light + ', #' + themeswitcher_id_dark).click(function () {

        const rdo = $('#' + this.id + '-radio');

        if (!rdo.prop('checked')
            && !$(this).hasClass(active_theme_button)) {

            // reset / set active state
            theme_switcher_set_active($(this));

            // reset / set update the body tag
            adjust_theme_on_body_tag($(this).attr('id'));

            // reset / set checked state
            $('.themeswitcher-radio').each(function() {
                $(this).prop('checked', false);
            });
            rdo.prop('checked', true);

            // save to azure as a preference setting (also updates encrypted preferences cookie)
            setPrefsInAzure($('#caf-theme-switcher-hidden-form'));
        }
    });

});

function theme_switcher_set_active(e) {
    $('.' + active_theme_button).each(function() {
        $(this).removeClass(active_theme_button);
    });

    $(e).addClass(active_theme_button);
}