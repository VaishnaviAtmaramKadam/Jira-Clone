package com.example.jira;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.MongoTransactionManager;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class JiraApplicationTests {

	@Autowired
	private MongoTransactionManager mongoTransactionManager;

	@Test
	void contextLoads() {
	}

	@Test
	void mongoTransactionManagerIsConfigured() {
		assertNotNull(mongoTransactionManager);
	}

}
