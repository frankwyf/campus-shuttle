# Third-party components

Dependencies retain their respective licenses. The npm lockfile records declared licenses where available. Maven and Flutter dependencies can be inspected in their package metadata and upstream license files.

The release workflow generates a CycloneDX inventory for packaged API libraries and locked client packages. The separate [Android native inventory and platform review](docs/native-dependencies.md) records resolved modules and available license declarations. Review all required notices and platform terms before distributing signed mobile applications.

The generated native project includes Flutter templates under [BSD-3-Clause](licenses/Flutter-BSD-3-Clause.txt). The Gradle wrapper is distributed under the [Apache License 2.0](licenses/Gradle-LICENSE.txt).
