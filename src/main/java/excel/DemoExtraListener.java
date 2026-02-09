package excel;

import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.metadata.CellExtra;
import com.alibaba.excel.read.listener.ReadListener;

public class DemoExtraListener implements ReadListener {

	@Override
	public void invoke(Object data, AnalysisContext context) {
		// TODO Auto-generated method stub

	}

	@Override
	public void doAfterAllAnalysed(AnalysisContext context) {
		// TODO Auto-generated method stub

	}

	@Override
	public void extra(CellExtra extra, AnalysisContext context) {
		System.out.println(extra);
	}
}
