package zhujie;

import java.util.Date;

import lombok.Data;

/**
 * @Description：
 * 
 * @Author：Bing
 * @Date：2021年12月15日 上午11:24:18
 */
@Data
public class A {

	@Excel(seqno = "A")
	private String a;
	@Excel(seqno = "B")
	private Integer b;
	@Excel(seqno = "C")
	private Float c;
	@Excel(seqno = "D")
	private Double d;
	@Excel(seqno = "E")
	private Boolean e;
	@Excel(seqno = "F", pattern = "yyyy-MM-dd")
	private Date f;

}
