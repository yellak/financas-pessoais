package br.com.financas.backend;

import java.util.Arrays;

import br.com.financas.backend.usuario.ComandoConvites;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BackendApplication {

	public static void main(String[] args) {
		if (args.length > 0 && args[0].equals("convites")) {
			System.exit(ComandoConvites.executar(Arrays.copyOfRange(args, 1, args.length)));
		}
		SpringApplication.run(BackendApplication.class, args);
	}

}
