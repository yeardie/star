package test;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * @Description：
 * 
 * @Author：Bing
 * @Date：2021年12月3日 上午10:17:58
 */

@Mapper(componentModel = "spring")
public interface MapConverter {

	@Mapping(target = "nameVo", source = "name")
	@Mapping(target = "birthdayVo", dateFormat = "yyyy-MM-dd HH:mm:ss")
	PeopleVo studentToStudentVO(People pe);
}
