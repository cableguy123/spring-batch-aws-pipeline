package com.eob.batch.job;

import javax.sql.DataSource;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.database.BeanPropertyItemSqlParameterSourceProvider;
import org.springframework.batch.item.database.JdbcBatchItemWriter;
import org.springframework.batch.item.database.builder.JdbcBatchItemWriterBuilder;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.InputStreamResource;
import org.springframework.transaction.PlatformTransactionManager;

import com.eob.batch.dto.OrderDto;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

@Configuration
public class OrderBatchConfig {

    @Value("${cloud.aws.s3.bucket}")
    private String bucketName;

    @Value("${cloud.aws.s3.file")
    private String fileName;

    @Bean
    @StepScope
    public FlatFileItemReader<OrderDto> s3Reader(S3Client s3Client) {
        GetObjectRequest request = GetObjectRequest.builder()
        .bucket(bucketName)
        .key(fileName)
        .build();

        ResponseInputStream<GetObjectResponse> s3Object = s3Client.getObject(request);

        return new FlatFileItemReaderBuilder<OrderDto>()
        .name("s3CsvReader")
        .resource(new InputStreamResource(s3Object))
        .delimited()
        .names("storeCode", "itemCode", "quantity", "unitPrice", "orderDate")
        .linesToSkip(1)
        .targetType(OrderDto.class)
        .build();
    }

    @Bean
    public ItemProcessor<OrderDto, OrderDto> processor() {
        return item -> {
            int totalPrice = item.getQuantity() * item.getUnitPrice();
            item.setTotalPrice(totalPrice);
            System.out.println("가공 중인 데이터: " + item);
            return item;
        };
    }

    @Bean
    public JdbcBatchItemWriter<OrderDto> writer(DataSource dataSource) {
        return new JdbcBatchItemWriterBuilder<OrderDto>()
        .dataSource(dataSource)
        .sql("INSERT INTO eob_order_history (store_code, item_code, quantity, unit_price, total_price, order_date) " +
        "VALUES (:storeCode, :itemCode, :quantity, :unitPrice, :totalPrice, CAST(:orderDate AS DATE))")
        .itemSqlParameterSourceProvider(new BeanPropertyItemSqlParameterSourceProvider<>())
        .build();
    }

    @Bean
    public Job orderImportJob(JobRepository jobRepository, Step orderImportStep) {
        return new JobBuilder("orderImportStep", jobRepository)
        .start(orderImportStep)
        .build();
    }

    @Bean
    public Step orderImportStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                FlatFileItemReader<OrderDto> s3Reader, // 👈 조립 완료!
                                ItemProcessor<OrderDto, OrderDto> processor,
                                JdbcBatchItemWriter<OrderDto> writer) {
        return new StepBuilder("orderImportStep", jobRepository)
                .<OrderDto, OrderDto>chunk(10, transactionManager)
                .reader(s3Reader)
                .processor(processor)
                .writer(writer)
                .build();
    }
}
