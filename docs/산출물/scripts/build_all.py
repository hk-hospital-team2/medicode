"""산출물 전부 다시 만들기: 그림 → xlsx → pptx → docx → 결과보고서 → 파일 속성 정리
사용: cd docs/산출물/scripts && python build_all.py
필요: Python(openpyxl, python-docx, python-pptx, Pillow), Node mmdc(@mermaid-js/mermaid-cli 12), Chrome, _template/ 에 학원 양식"""
import glob
import os
import shutil
import subprocess
import sys

import docx
import openpyxl
import pptx

from meta import BUILD, OUT_DIR

HERE = os.path.dirname(os.path.abspath(__file__))
WHO = "한경닷컴 IT교육센터 2조 MediCode"


def run(script):
    print(f"── {script}")
    subprocess.run([sys.executable, os.path.join(HERE, script)], check=True, cwd=HERE)


def clean_props():
    """양식에서 따라온 작성자 이름 등을 팀 이름으로 바꿈(공개 저장소)"""
    for f in glob.glob(os.path.join(OUT_DIR, "*.*")):
        ext = f.rsplit(".", 1)[-1]
        if ext == "docx":
            d = docx.Document(f)
            p = d.core_properties
            p.author = p.last_modified_by = WHO
            p.comments = ""
            d.save(f)
        elif ext == "pptx":
            d = pptx.Presentation(f)
            p = d.core_properties
            p.author = p.last_modified_by = WHO
            p.comments = ""
            d.save(f)
        elif ext == "xlsx":
            wb = openpyxl.load_workbook(f)
            wb.properties.creator = wb.properties.lastModifiedBy = WHO
            wb.save(f)
    print("── 파일 속성: 작성자 =", WHO)


if __name__ == "__main__":
    run("build_diagrams.py")
    shutil.copy(os.path.join(BUILD, "mindmap.png"), os.path.join(OUT_DIR, "1.마인드맵.png"))
    run("build_xlsx.py")
    run("build_pptx.py")
    run("build_docx.py")
    run("build_report.py")
    run("build_slides.py")
    clean_props()
