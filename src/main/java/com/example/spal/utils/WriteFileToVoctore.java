package com.example.spal.utils;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.DefaultContentFormatter;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.model.transformer.KeywordMetadataEnricher;
import org.springframework.ai.model.transformer.SummaryMetadataEnricher;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.ContentFormatTransformer;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
@RequiredArgsConstructor
@Component
public class WriteFileToVoctore {

    private final VectorStore vectorStore;
    private final ChatModel chatModel;


    public void writeToVectorStore(Resource resource) {
        // 1. 加载 (Loading): 使用 TikaDocumentReader
        // Tika 负责读取并提取多格式文档的全部文本内容 (通常为一个或几个大 Document)
        TikaDocumentReader reader = new TikaDocumentReader(resource);
        List<Document> initialDocuments = reader.read();

        // 如果文件为空或无法解析，提前退出
        if (initialDocuments.isEmpty()) {
            System.out.println("警告: 文件 " + resource.getFilename() + " 未能提取任何内容。");
            return;
        }
        System.out.println("解析完毕，开始分割");
        // 2. 分割 (Splitting): 使用 TokenTextSplitter
        // 将大块文本安全地分割成适合 LLM 上下文的小块
        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(50) // 每个文本分块所包含的token数量的目标值（默认值：800）
                .withMinChunkSizeChars(10) //每个文本块的最小字符数（默认值：350）
                .withMinChunkLengthToEmbed(1) //要包含的分块的最小长度（默认值：5）
                .withMaxNumChunks(3) //从文本中生成的分块的最大数量（默认值：10000）；实际数量比设置多1个
                .withKeepSeparator(true) //保留分隔符：是否在分块中保留分隔符（如换行符）（默认值：true）
                .build();
        List<Document> splitDocuments = splitter.apply(initialDocuments);
        System.out.println("分割完毕，开始生成关键词");

        // 3. 增强/富集 (Enriching): 使用 Summary 和 Keyword Enricher
        // 注意：Enricher 需要 LLM (通过 ChatClient) 来生成新的元数据

        // 3a. 关键词富集
        KeywordMetadataEnricher keyEnricher=new ZhKeywordMetadataEnricher(chatModel,5);
        List<Document> enrichedWithKeywords = keyEnricher.apply(splitDocuments);
        System.out.println("关键词生成完毕，开始生成摘要");
        // 3b. 摘要富集 (为每个块生成摘要)
        // 初始化SummaryMetadataEnricher
        SummaryMetadataEnricher summaryEnricher = new SummaryMetadataEnricher(chatModel,
                List.of(SummaryMetadataEnricher.SummaryType.PREVIOUS, SummaryMetadataEnricher.SummaryType.CURRENT, SummaryMetadataEnricher.SummaryType.NEXT),
                """
                以下是该部分的内容：
                {context_str}
                概述该部分的主要主题和相关实体。
                摘要：""", //提示词改为中文的
                MetadataMode.ALL);
        List<Document> enrichedWithSummary = summaryEnricher.apply(enrichedWithKeywords);
        System.out.println("摘要生成完毕，开始格式化");
        // 4. 格式化 (Formatting): 使用 ContentFormatTransformer (可选)
        // 确保元数据（如 keywords, summary, source）被格式化为键值对字符串，便于 LLM 使用
        DefaultContentFormatter formatter= DefaultContentFormatter.builder().build();
        ContentFormatTransformer formatTransformer =new ContentFormatTransformer(formatter);
        List<Document> finalDocuments = formatTransformer.apply(enrichedWithSummary);
        System.out.println("格式化完毕，开始存储");
        // 5. 存储 (Storing): 写入向量库
        vectorStore.add(finalDocuments);
    }

    /**
     * 由于KeywordMetadataEnricher的默认提示语是英文，因此得到的答案有可能也是英文，因此这里重写一下KeywordMetadataEnricher的提示语
     */
    static class ZhKeywordMetadataEnricher extends KeywordMetadataEnricher {

        private final ChatModel chatModel;

        private final int keywordCount;

        public static final String KEYWORDS_TEMPLATE = """
                {context_str}. 为这份文档提供%s个独特的关键词。格式为以逗号分隔的列表。关键词：""";

        public ZhKeywordMetadataEnricher(ChatModel chatModel, int keywordCount) {
            super(chatModel, keywordCount);
            this.chatModel = chatModel;
            this.keywordCount = keywordCount;
        }

        @Override
        public List<Document> apply(List<Document> documents) {
            for (Document document : documents) {
                var template = new PromptTemplate(String.format(KEYWORDS_TEMPLATE, this.keywordCount));
                Prompt prompt = template.create(Map.of(CONTEXT_STR_PLACEHOLDER, document.getText()));
                String keywords = this.chatModel.call(prompt).getResult().getOutput().getText();
                document.getMetadata().putAll(Map.of("excerpt_keywords", keywords));
            }
            return documents;
        }
    }
}
