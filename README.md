
# MetaProteomeAnalyzer (MPA)

**MetaProteomeAnalyzer (MPA)** is a scientific software platform for the identification, analysis, and visualization of metaproteomics and proteomics data.

- [News & Release Notes](#news--release-notes)
- [Downloads](#downloads)
- [Introduction](#introduction)
- [MPA Portable](#mpa-portable)
- [Features](#features)
- [Command-Line Usage](#command-line-usage)
- [MzIdentML Import](#mzidentml-import)
- [System Requirements](#system-requirements)
- [Conda Package](#conda-package)
- [Starting the MPA GUI](#starting-the-mpa-gui)
- [Publications](#publications)

---

## News & Release Notes

### MPA Portable 2.1.0 — December 2026

**Version 2.1.0** introduces performance improvements, bug fixes, and additional tests.

**Performance improvements**
- Up to 10× faster MGF spectrum loading.
- Significantly faster indexing of large FASTA databases through buffered file reading, batch sorting, and bulk loading of peptide indexes.
- Faster theoretical fragment ion calculation in the spectrum viewer, reducing computational complexity from quadratic to linear in peptide length.

**Reliability and bug fixes**
- Peptide indexes are now registered only after successful completion. Interrupted index creation is automatically repeated instead of reusing incomplete indexes.
- Existing peptide indexes created with previous versions remain compatible.
- Fixed the disabled "Start Searching" button after database indexing.
- Fixed taxonomy charts at spectrum level, where spectrum matches were not correctly assigned to their proteins.

**Testing**
- Added unit tests for FASTA indexing, tryptic digestion, fragment ion calculation, and search button state management.

### Previous releases

<details>
<summary><strong>MPA Portable 2.0.0 — December 2019</strong></summary>

- Added direct integration with the [Unipept web interface](https://unipept.ugent.be/). Identified peptides can be submitted directly via *MPA Export → Export peptides to Unipept*.
- Updated UniProt JAPI to version 1.0.28.

</details>

<details>
<summary><strong>MPA Portable 1.9.0 — June 2019</strong></summary>

- Added full Maven support.
- Updated UniProt JAPI to version 1.0.26, fixing errors during retrieval of UniProt metadata.
- Various minor bug fixes.

</details>

<details>
<summary><strong>MPA Portable 1.8.0 — November 2017</strong></summary>

- Added command-line configuration of MS-GF+ fragmentation methods (CID, ETD, HCD).
- Updated UniProt JAPI to version 1.0.16.
- Added batch scripts to the main software directory.
- Various bug fixes and code improvements.

</details>

<details>
<summary><strong>MPA Portable 1.7.0 — August 2017</strong></summary>

- Introduced taxon-based two-step database searching alongside the protein-based strategy.
- Updated MapDB to version 3.0.5 to accelerate peptide indexing.
- Made peptide indexing an optional command-line feature.
- Disabled emPAI and NSAF quantification in the GUI to improve result retrieval performance.

</details>

---

## Downloads

| Resource | Description |
|---|---|
| [**MPA Portable 2.1.0**](https://github.com/thilus/meta-proteome-analyzer/releases/tag/portable-v2.1.0) | Latest software release for Windows and Linux |
| [Example dataset](https://github.com/compomics/meta-proteome-analyzer/raw/master/test/de/mpa/resources/Ebendorf1.zip) | Microbial community dataset from the Ebendorf biogas plant |
| [Example FASTA database](https://github.com/compomics/meta-proteome-analyzer/raw/master/test/de/mpa/resources/fasta/uniprot_methanomicrobiales.fasta) | Methanomicrobiales protein sequences in UniProtKB FASTA format |
| [MPA Tutorial (PDF)](https://github.com/compomics/meta-proteome-analyzer/raw/master/docu/MPA_Portable_Tutorial.pdf) | Guided tutorial covering the graphical and command-line interfaces |

---

## Introduction

**MetaProteomeAnalyzer (MPA)** is a scientific software application for the identification, analysis, and visualization of metaproteomics and proteomics data.

Developed in Java, MPA combines MS/MS spectrum processing and database searching with an intuitive graphical user interface. It provides interactive tools for exploring protein identifications and investigating the taxonomic and functional composition of complex microbial communities.

MPA also supports command-line execution, enabling automated and high-throughput data processing workflows.

## MPA Portable

**MPA Portable** is a lightweight, standalone application for protein identification and in-depth analysis of metaproteomics and proteomics datasets.

The software supports the following database search engines:

- [Comet](http://comet-ms.sourceforge.net/)
- [MS-GF+](https://bix-lab.ucsd.edu/pages/viewpage.action?pageId=13533355)
- [X!Tandem](http://www.thegpm.org/tandem/)

MGF files are used as input for MS/MS spectra. User-provided protein sequence databases in FASTA format (preferably downloaded from UniProtKB) are automatically processed and indexed.

**No separate installation is required.** MPA Portable can be started directly on a desktop computer or laptop by executing the provided JAR file or startup script.

Alternatively, MPA can be operated through its command-line interface:

[MetaProteomeAnalyzerCLI — Documentation](https://github.com/compomics/meta-proteome-analyzer/wiki/MetaProteomeAnalyzerCLI)

---

## Features

MPA provides a comprehensive set of features for metaproteomics data analysis:

### Data processing and identification

- MS/MS-based shotgun proteomics and metaproteomics analysis.
- Integration of Comet, MS-GF+, and X!Tandem search engines.
- Automatic processing and indexing of FASTA databases.
- Import and re-analysis of mzIdentML results from external proteomics tools.

### Metaproteomics analysis

- Taxonomic profiling and visualization.
- Functional analysis of ontologies, pathways, and enzymes.
- Grouping of redundant protein identifications into so-called *meta-proteins* (protein groups).
- Label-free quantification methods.

### Visualization and workflow management

- Intuitive graphical user interface.
- Project management for MS/MS experiments.
- Interactive result exploration and overview.
- Command-line interface for automated and high-throughput processing.
- Cross-platform, portable application.

---

## Command-Line Usage

MPA can also be executed directly from the command line, making it suitable for automated workflows and high-throughput data processing.

For detailed instructions and available parameters, see:

[MetaProteomeAnalyzerCLI — Command-Line Documentation](https://github.com/compomics/meta-proteome-analyzer/wiki/MetaProteomeAnalyzerCLI)

---

## MzIdentML Import

MPA supports the import of identification results in the **mzIdentML** format.

This allows users to import and analyze results generated by external database search engines and other proteomics software, providing interoperability with existing proteomics workflows.

See the [MzIdentML Import Documentation](https://github.com/compomics/meta-proteome-analyzer/wiki/MzIdentML-Import) for details.

---

## System Requirements

| Requirement | Recommendation |
|---|---|
| Operating system | Windows or Linux (64-bit) |
| Java | Java 8 or later (64-bit JRE/JDK; built for Java 8, also tested with Java 21) |
| RAM | 4 GB minimum; 8–16 GB recommended for large databases and result sets (the launch scripts default to `-Xmx3000m`, adjustable in `mpa-portable.bat` / `mpa-portable.sh`) |
| Disk space | Free space of roughly 2–3× the FASTA file size next to the database, for the FASTA and peptide index files and temporary files created during peptide indexing |

MPA has been tested on Windows 7/8/10/11 and various Linux distributions.

### Java installation

Before starting MPA Portable, make sure Java is installed and available from your command line.

To check your Java version, open a terminal or command prompt and execute:

```bash
java -version
```

If Java is not installed, download it from [Java.com](https://www.java.com/download/).

### Downloading MPA

Download the latest release from the [MPA GitHub Releases page](https://github.com/compomics/meta-proteome-analyzer/releases).

Choose the `mpa-portable-X.Y.Z.zip` archive corresponding to the latest version.

---

## Conda Package

MPA Portable is also available as a package through the [Bioconda](https://bioconda.github.io/) channel.

If you have [Miniconda](https://docs.conda.io/projects/miniconda/en/latest/) or another Conda distribution installed, execute:

```bash
conda install -c bioconda mpa-portable
```

---

## Starting the MPA GUI

### Windows

1. Download and extract the MPA Portable ZIP archive.
2. Open the extracted directory.
3. Double-click `mpa-portable.bat`.

### Linux

1. Download and extract the MPA Portable ZIP archive.
2. Open a terminal in the extracted directory.
3. Make the startup script executable if necessary:

```bash
chmod +x mpa-portable.sh
```

4. Start MPA:

```bash
./mpa-portable.sh
```

### Starting the JAR file directly

Alternatively, you can start MPA by double-clicking the JAR file.

However, this method does not provide the same flexibility for configuring the maximum memory allocation.

To specify the maximum heap size manually, use:

```bash
java -XmxXXXXm -jar mpa-portable-X.Y.Z.jar
```

Replace `XXXX` with the desired maximum memory allocation in megabytes (e.g., `8192` for 8 GB).

---

## Publications

If you use MetaProteomeAnalyzer in a scientific publication, please cite the following references:

1. Muth et al. (2018). *MPA Portable: A Stand-Alone Software Package for Analyzing Metaproteome Samples on the Go.* Analytical Chemistry, 90(1), 685–689. [PubMed](https://www.ncbi.nlm.nih.gov/pubmed/29215871).

2. Muth et al. (2015). *The MetaProteomeAnalyzer: a powerful open-source software suite for metaproteomics data analysis and interpretation.* Journal of Proteome Research, 14(3), 1557–1565. [PubMed](https://www.ncbi.nlm.nih.gov/pubmed/25660940).

Thank you for citing the relevant publications when using MPA in your research.

---

**Original project repository:** [github.com/compomics/meta-proteome-analyzer](https://github.com/compomics/meta-proteome-analyzer)
