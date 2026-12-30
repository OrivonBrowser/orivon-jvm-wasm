import org.apache.poi.xssf.usermodel.*;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
public class Main {
    public static void main(String[] a) throws Exception {
        for (boolean x : new boolean[] {true, false}) {
            try (Workbook wb = x ? new XSSFWorkbook() : new HSSFWorkbook()) {
                var sh = wb.createSheet("s");
                for (int i = 0; i < 800; i++) { var r = sh.createRow(i); r.createCell(0).setCellValue("row " + i); r.createCell(1).setCellValue(i * 1.5); r.createCell(2).setCellFormula("B" + (i + 1) + "*2"); }
                sh.createRow(800).createCell(1).setCellFormula("SUM(B1:B800)+SUM(C1:C800)");
                wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
                sh.autoSizeColumn(0);
                try (var o = new java.io.FileOutputStream("w")) { wb.write(o); }
            }
            try (Workbook wb = WorkbookFactory.create(new java.io.File("w"))) {
                var sh = wb.getSheetAt(0);
                System.out.println(sh.getPhysicalNumberOfRows() + " " + sh.getRow(799).getCell(0).getStringCellValue() + " " + sh.getRow(800).getCell(1).getNumericCellValue() + " " + new DataFormatter(java.util.Locale.US).formatCellValue(sh.getRow(3).getCell(1)));
            }
        }
    }
}
