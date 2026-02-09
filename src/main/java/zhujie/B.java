package zhujie;

import lombok.Data;

@Data
public class B {
	@Excel(seqno = "A")
	private String a1;
	@Excel(seqno = "B")
	private Data b1;
}
