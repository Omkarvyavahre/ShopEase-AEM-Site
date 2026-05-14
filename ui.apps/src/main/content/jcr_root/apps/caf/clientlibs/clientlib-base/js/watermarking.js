
<!-- watermarking JS for detail, card and list views -->
async function applyWatermark() {
    if ($('.caf-watermark').length > 0 || $('.caf-watermark-small').length > 0 || $('.caf-watermark-large').length > 0) {

        const email = await getEmail();

        const stylesArray = ['.caf-watermark', '.caf-watermark-small', '.caf-watermark-large'];

        for (let index = 0; index < stylesArray.length; ++index) {
            const style = stylesArray[index];
            if ($(style).length > 0) {
                const styles = style + '::before{ content: "' + (email + " ").repeat(100) + '";}';
                $("<style />").html(styles).appendTo("body");
            }
        }
    }

    hideCAFLoader();
}

$(document).ready(function () {
    (async () => {
        await (applyWatermark());
    })();
});
