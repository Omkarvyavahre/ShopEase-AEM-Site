let currentUserEmail = null;

function getEmail() {
    if (currentUserEmail) {
        return currentUserEmail;
    }
    else {
        return new Promise((resolve, reject) => {
            $.get("/conf/caf/services/currentuser.json")
                .then(({ email })=> {
                    currentUserEmail = email;
                    resolve(email);
                });
        });
    }
}