package com.example.spal.config;



import com.example.spal.utils.RRFFusionProcessor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.generation.augmentation.QueryAugmenter;
import org.springframework.ai.rag.preretrieval.query.expansion.MultiQueryExpander;
import org.springframework.ai.rag.preretrieval.query.transformation.CompressionQueryTransformer;
import org.springframework.ai.rag.preretrieval.query.transformation.QueryTransformer;
import org.springframework.ai.rag.retrieval.join.DocumentJoiner;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import redis.clients.jedis.JedisPooled;

import javax.print.Doc;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static com.example.spal.constans.SystemConstants.CUSTOMER_SERVICE_SYSTEM;


@Configuration
public class CommonConfiguration {




    @Bean
    public RedisVectorStore myRedisVectorStore(EmbeddingModel embeddingModel) {
        JedisPooled jedis = new JedisPooled("localhost", 6381);
        return RedisVectorStore.builder(jedis, embeddingModel)
                .indexName("spring_ai_index")
                .prefix("doc")
                .initializeSchema(true)
                .build();
    }

    @Bean
    public VectorStore vectorStore(RedisVectorStore myRedisVectorStore) {
        return myRedisVectorStore;
    }


    @Bean
    public ChatClient.Builder chatClientBuilder(OllamaChatModel model) {
        return ChatClient.builder(model)
                .defaultSystem(CUSTOMER_SERVICE_SYSTEM);
    }





    @Bean
    public ChatClient serviceChatClient(
            OllamaChatModel model,
            ChatMemory chatMemory,
            ToolCallbackProvider toolCallbackProvider, // 注入 MCP 客户端的工具提供者
            VectorStore vectorStore
    ) {

        ChatClient.Builder chatClientBuilder = ChatClient.builder(model);

        // 1. Pre-Retrieval模块
        // 1.1 CompressionQueryTransformer ：利用大模型将历史记录和后续问题压缩为一个独立的查询
        PromptTemplate promptTemplate1=new PromptTemplate("""
                根据以下对话历史和后续的查询，您的任务是综合提炼出一个简洁、独立的查询语句，该语句应包含历史对话中的相关信息。
                                确保独立的查询语句清晰、具体，并能准确反映用户意图。
                                对话历史：
                                {history}
                                后续询问：{query}
                                
                                独立查询：                                     
                """);
        QueryTransformer queryTransformer=CompressionQueryTransformer
                .builder()
                .chatClientBuilder(chatClientBuilder)
                .promptTemplate(promptTemplate1)
                .build();



        // 1.2 MultiQueryExpander：将问题变成多个角度的问题
        MultiQueryExpander queryExpander = MultiQueryExpander.builder()
                .chatClientBuilder(chatClientBuilder)
                .numberOfQueries(3)
                .includeOriginal(true)
                .build();


        // 2. Retrieval模块
        // 2.1 VectorStoreDocumentRetriever：查询向量数据库，相似度大于等于0.3的前2条记录，并且来自官方网站的文档
        DocumentRetriever documentRetriever = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore)
                .similarityThreshold(0.1)
                .topK(2)
                .filterExpression(new FilterExpressionBuilder().eq("source", "官方网站").build())
                .build();


        // 2.2 自定义DocumentJoiner：将多个查询结果的文档采用RRF算法进行去重和排序，
        DocumentJoiner documentJoiner = new DocumentJoiner(){
            private final RRFFusionProcessor fusionProcessor = new RRFFusionProcessor(60);
            @Override
            public List<Document> join(Map<Query, List<List<Document>>> documentsForQuery) {
                if(documentsForQuery!=null){
                    List<List<Document>> documents = new ArrayList<>();
                    Iterator<Query> iterator = documentsForQuery.keySet().iterator();
                    while (iterator.hasNext()){
                        List<List<Document>> lists = documentsForQuery.get(iterator.next());
                        if(lists!=null){
                            documents.add(lists.get(0));
                        }
                    }
                    return fusionProcessor.fuseRankings(documents);
                }else{
                    return List.of();
                }
            }
        };


        // 4. Generation模块
        // 4.1 QueryAugmenter：组装最后的问题
        PromptTemplate promptTemplate2 = new PromptTemplate("""
                以下为相关背景信息。
                ---------------------
                {context}
                ---------------------
                
                根据提供的背景信息且没有先入为主的观念，回答问题。
                请遵循以下规则：
                1.如果问题不涉及任何背景信息（例如：问候、闲聊），根据情形自行回答
                2. 如果答案不在所提供的信息中，那就直接说你不知道。
                3. 避免使用诸如“根据上下文……”或“所提供的信息……”这样的表述。
                查询：{query}
                回答：
                """);
        QueryAugmenter queryAugmenter = ContextualQueryAugmenter.builder()
                .promptTemplate(promptTemplate2)
                .allowEmptyContext(true)
                .build();

        RetrievalAugmentationAdvisor ragAdvisor = RetrievalAugmentationAdvisor.builder()
                .queryTransformers(queryTransformer) // 注册queryTransformer
                .queryExpander(queryExpander) // 注册queryExpander
                .documentRetriever(documentRetriever) // 注册documentRetriever
                .documentJoiner(documentJoiner) // 注册documentJoiner
                .queryAugmenter(queryAugmenter) // 注册queryAugmenter
                .build();


        MessageChatMemoryAdvisor memoryAdvisor = MessageChatMemoryAdvisor.builder(chatMemory).build();
        return ChatClient.builder(model)
                .defaultSystem(CUSTOMER_SERVICE_SYSTEM)
                .defaultAdvisors(
                        ragAdvisor,  //通过Advisors的方法对向量数据库进行封装
                        memoryAdvisor, // 会话记忆
                        new SimpleLoggerAdvisor()) // 日志记录
                // **核心修改：使用 defaultToolCallbacks()**
                .defaultToolCallbacks(toolCallbackProvider) // 将 ToolCallbackProvider 放入 List 中传递
                .build();
    }


}
