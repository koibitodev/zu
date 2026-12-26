// ===START===
// @name Rust project
// @description Rename a newly created -r directory and scaffold a Cargo project.
// @version 1.0.0
// @author ZU
// @api 1
// @trigger onDirectoryCreate
// ===END===
if (event.type === "onDirectoryCreate" && event.name.endsWith("-r")) {
    const name = event.name.slice(0, -2);
    if (/^[A-Za-z][A-Za-z0-9_-]*$/.test(name)) {
        const target = event.directory + "/" + name;
        if (!fs.exists(target)) {
            fs.rename(event.path, target);
            debug.log("Renamed " + event.path + " to " + target);
            fs.mkdir(target + "/src");
            fs.writeText(target + "/Cargo.toml", '[package]\nname = "' + name + '"\nversion = "0.1.0"\nedition = "2024"\n\n[dependencies]\n');
            fs.writeText(target + "/src/main.rs", 'mod cli;\nmod utils;\nfn main() { cli::run(); }\n');
            fs.writeText(target + "/src/cli.rs", 'pub fn run() { println!("{}", crate::utils::greeting()); }\n');
            fs.writeText(target + "/src/utils.rs", 'pub fn greeting() -> &\'static str { "Hello, world!" }\n');
            debug.log("Created Rust scaffold in " + target);
            za.refresh();
        } else {
            debug.log("Skipped: destination already exists: " + target);
        }
    }
}
