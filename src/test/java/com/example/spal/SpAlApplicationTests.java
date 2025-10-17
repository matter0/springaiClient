package com.example.spal;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;

@SpringBootTest
class SpAlApplicationTests {
    @Autowired
    private VectorStore vectorStore;
    @Autowired
    private ChatClient serviceChatClient;

    @Test
    void testChatWithVectorStore() {
        var response = serviceChatClient.prompt("OpenAI是什么").call().content();
        System.out.println("模型回答：\n" + response);
    }
    @Test
    public void addVectorData(){
            Document document1 = new Document("""
                ChatGLM3 是北京智谱华章科技有限公司和清华大学 KEG 实验室联合发布的对话预训练模型。ChatGLM3-6B 是 ChatGLM3 系列中的开源模型，在保留了前两代模型对话流畅、部署门槛低等众多优秀特性的基础上，ChatGLM3-6B 引入了更多的特性。\n
                北京智谱华章科技有限公司是一家来自中国的公司，致力于打造新一代认知智能大模型，专注于做大模型创新。
                """);
            document1.getMetadata().put("source", "官方网站");

            Document document2 = new Document("""
                OpenAI，是一家开放人工智能研究和部署公司，其使命是确保通用人工智能造福全人类。创立于2015年12月，总部位于美国旧金山。现由营利性公司OpenAI LP及非营利性母公司OpenAI Inc组成。
                """);
            document2.getMetadata().put("source", "官方网站");

            Document document3 = new Document("""
                ChatGLM3是由智谱清言开发的，是北京智谱华章科技有限公司推出的生成式AI助手，于2023年8月31日正式上线。 2024年8月29日，智谱清言APP支持视频通话功能。
                智谱清言基于智谱AI自主研发的中英双语对话模型还开发了ChatGLM、ChatGLM2、ChatGLM3、ChatGLM4等大模型。
                """);
            document3.getMetadata().put("source", "官方网站");

            Document document4 = new Document("""
                ChatGLM3 是由清华大学技术成果转化企业智谱AI研发的支持中英双语的对话机器人，基于千亿参数基座模型GLM架构开发。该模型通过多阶段训练流程形成通用对话能力，具备问答交互、代码生成、创意写作等功能，其开源版本ChatGLM-6B自2023年3月启动内测以来已形成广泛影响力。\n
                截至2024年3月，智谱AI通过该技术实现了2000多家生态合作伙伴的应用落地，并在多模态技术上持续突破，推出了视频生成等创新功能。清华大学是中国排名top2的学校。
                """);
            document4.getMetadata().put("source", "百度百科");

            List<Document> list = new ArrayList<>();
            list.add(document1);
            list.add(document2);
            list.add(document3);
            list.add(document4);
           vectorStore.add(list);


    }

    @Test
    void testDocumentRetrieval() {
        // 1. 定义一个与您添加的文档高度相关的查询文本
        String query = "哪个部门负责技术支持？"; // 假设您添加了一份关于公司部门的文档

        // 2. 执行相似性搜索，获取最相似的 3 个文档
        List<Document> documents = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(query)
                        .topK(3)// 检索最相似的 3 个结果
                        .similarityThreshold(0.7) // 设置相似度阈值（可选）
                        .build());

        // 3. 断言和验证结果
        System.out.println("--- 检索到的文档 ---");
        documents.forEach(doc -> {
            System.out.println("内容: " + doc.getText().substring(0, Math.min(doc.getText().length(), 100)) + "...");
            System.out.println("元数据: " + doc.getMetadata());
            System.out.println("---------------------");
        });

        // 断言：检查是否找到了至少一个文档
        assertFalse(documents.isEmpty(), "Redis Vector Store 中没有找到任何匹配的文档。");

        // 断言：检查文档内容是否包含预期关键字
        // assertTrue(documents.get(0).getContent().contains("技术支持"), "检索到的文档内容不正确。");
    }
    @Test
    void testVectorStoreSearch() {
        var docs = vectorStore.similaritySearch("OPenAI是什么");
        System.out.println("检索结果数量：" + docs.size());
        docs.forEach(System.out::println);
    }

}

