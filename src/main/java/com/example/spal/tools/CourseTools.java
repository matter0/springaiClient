package com.example.spal.tools;


import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import com.example.spal.entity.po.Course;
import com.example.spal.entity.po.CourseReservation;
import com.example.spal.entity.po.School;
import com.example.spal.entity.query.CourseQuery;
import com.example.spal.service.ICourseReservationService;
import com.example.spal.service.ICourseService;
import com.example.spal.service.ISchoolService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@RequiredArgsConstructor
@Component
public class CourseTools {
    private final ICourseService courseService;
    private final ISchoolService schoolService;
    private final ICourseReservationService courseReservationService;

    @Tool(description = "测试工具是否正常工作")
    public String testTool() {
        return "工具调用成功！当前时间: " + System.currentTimeMillis();
    }

    @Tool(description = "这是queryCourse工具，根据条件查询课程")
    public List<Course> queryCourse(@ToolParam(required = false, description = "课程查询条件") CourseQuery query) {
        QueryChainWrapper<Course> wrapper = courseService.query();
        
        if (query != null) {
            wrapper
                .eq(query.getType() != null, "type", query.getType())
                .le(query.getEdu() != null, "edu", query.getEdu());
            if (query.getSorts() != null) {
                for (CourseQuery.Sort sort : query.getSorts()) {
                    if (sort != null && sort.getField() != null && sort.getAsc() != null) {
                        wrapper.orderBy(true, sort.getAsc(), sort.getField());
                    }
                }
            }
        }
        
        return wrapper.list();
    }

    @Tool(description = "这是queryAllSchools工具，查询所有校区")
    public List<School> queryAllSchools() {
        return schoolService.list();
    }

    @Tool(description = "生成课程预约单。当用户想要预约课程时使用此工具。参数：courseName(课程名称)、studentName(学生姓名)、contactInfo(联系方式)、school(校区名称)、remark(备注信息)。返回预约单号。")
    public String generateCourseReservation(
        String courseName, String studentName, String contactInfo, String school, String remark) {



        System.out.println("=== 工具调用开始 ===");
        System.out.println("课程名称: " + courseName);
        System.out.println("学生姓名: " + studentName);
        System.out.println("联系方式: " + contactInfo);
        System.out.println("校区: " + school);
        System.out.println("备注: " + remark);
        
        try {
            CourseReservation courseReservation = new CourseReservation();
            courseReservation.setCourse(courseName);
            courseReservation.setStudentName(studentName);
            courseReservation.setContactInfo(contactInfo);
            courseReservation.setSchool(school);
            courseReservation.setRemark(remark);
            
            System.out.println("准备保存预约记录...");
            boolean saveResult = courseReservationService.save(courseReservation);
            System.out.println("保存结果: " + saveResult);
            System.out.println("生成的ID: " + courseReservation.getId());
            
            String result = String.valueOf(courseReservation.getId());
            System.out.println("返回结果: " + result);
            System.out.println("=== 工具调用结束 ===");
            return result;
        } catch (Exception e) {
            System.err.println("工具调用出错: " + e.getMessage());
            e.printStackTrace();
            return "预约失败: " + e.getMessage();
        }
    }
}