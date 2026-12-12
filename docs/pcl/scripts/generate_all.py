"""すべての PCL を生成する。使い方: python3 docs/pcl/scripts/generate_all.py"""
import runpy
from pathlib import Path

SCRIPTS = [
    "spec_examples.py",
    "business_date.py",
    "error_handling.py",
    "definition_validation.py",
    "reload.py",
    "invariant.py",
    "architecture.py",
    "overload.py",
    "yaml_parser.py",
    "record_source.py",
    "daylight_saving.py",
    "performance.py",
    "examples.py",
]

here = Path(__file__).resolve().parent
for name in SCRIPTS:
    runpy.run_path(str(here / name), run_name="__main__")
